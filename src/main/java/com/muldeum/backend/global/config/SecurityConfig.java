package com.muldeum.backend.global.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.muldeum.backend.global.response.ApiResponse;
import com.muldeum.backend.user.repository.UserRepository;
import com.nimbusds.jose.jwk.source.ImmutableSecret;
import java.nio.charset.StandardCharsets;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.authorization.AuthorizationDecision;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.security.web.SecurityFilterChain;

@Configuration
public class SecurityConfig {
    @Bean
    org.springframework.security.crypto.password.PasswordEncoder passwordEncoder() {
        return new org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder();
    }

    @Bean
    SecretKey jwtKey(@Value("${auth.jwt.secret:}") String secret) {
        byte[] bytes = secret.getBytes(StandardCharsets.UTF_8);
        if (bytes.length < 32) {
            throw new IllegalArgumentException("JWT_SECRET must contain at least 32 UTF-8 bytes");
        }
        return new SecretKeySpec(bytes, "HmacSHA256");
    }

    @Bean
    JwtEncoder jwtEncoder(SecretKey key) {
        return new NimbusJwtEncoder(new ImmutableSecret<>(key));
    }

    @Bean
    JwtDecoder jwtDecoder(SecretKey key) {
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withSecretKey(key).macAlgorithm(MacAlgorithm.HS256).build();
        decoder.setJwtValidator(JwtValidators.createDefaultWithIssuer("muldeum"));
        return decoder;
    }

    @Bean
    SecurityFilterChain security(HttpSecurity http, ObjectMapper mapper, UserRepository users) throws Exception {
        var entryPoint = (org.springframework.security.web.AuthenticationEntryPoint) (request, response, error) -> {
            response.setStatus(401);
            response.setContentType("application/json;charset=UTF-8");
            mapper.writeValue(response.getOutputStream(),
                    ApiResponse.onFailure("COMMON401", "인증이 필요합니다."));
        };
        var denied = (org.springframework.security.web.access.AccessDeniedHandler) (request, response, error) -> {
            if (org.springframework.security.core.context.SecurityContextHolder.getContext().getAuthentication()
                    instanceof JwtAuthenticationToken jwt) {
                try {
                    boolean active = users.findById(Long.valueOf(jwt.getToken().getSubject()))
                            .map(user -> !user.isWithdrawalRequested()).orElse(false);
                    if (!active) {
                        entryPoint.commence(request, response, new org.springframework.security.authentication.BadCredentialsException("Inactive account"));
                        return;
                    }
                } catch (NumberFormatException ignored) {
                    entryPoint.commence(request, response, new org.springframework.security.authentication.BadCredentialsException("Invalid subject"));
                    return;
                }
            }
            response.setStatus(403);
            response.setContentType("application/json;charset=UTF-8");
            mapper.writeValue(response.getOutputStream(),
                    ApiResponse.onFailure("USER403", "닉네임 설정을 완료해 주세요."));
        };
        http.csrf(csrf -> csrf.disable())
                .cors(cors -> {})
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .exceptionHandling(errors -> errors.authenticationEntryPoint(entryPoint).accessDeniedHandler(denied))
                .oauth2ResourceServer(resource -> resource.jwt(jwt -> {})
                        .authenticationEntryPoint(entryPoint).accessDeniedHandler(denied))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(HttpMethod.OPTIONS, "/**").permitAll()
                        .requestMatchers("/health", "/swagger-ui.html", "/swagger-ui/**", "/v3/api-docs/**").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/auth/kakao").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/auth/signup", "/api/auth/login", "/api/auth/refresh", "/api/auth/logout").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/auth/check-login-id", "/api/users/check-nickname").permitAll()
                        .requestMatchers(HttpMethod.DELETE, "/api/users/me").authenticated()
                        .requestMatchers(HttpMethod.GET, "/api/users/me").authenticated()
                        .requestMatchers(HttpMethod.PATCH, "/api/users/me/nickname").authenticated()
                        .anyRequest().access((authentication, context) -> {
                            if (!(authentication.get() instanceof JwtAuthenticationToken jwt)) {
                                return new AuthorizationDecision(false);
                            }
                            try {
                                boolean ready = users.findById(Long.valueOf(jwt.getToken().getSubject()))
                                        .map(user -> !user.isWithdrawalRequested() && user.getNickname() != null).orElse(false);
                                return new AuthorizationDecision(ready);
                            } catch (NumberFormatException e) {
                                return new AuthorizationDecision(false);
                            }
                        }));
        return http.build();
    }
}
