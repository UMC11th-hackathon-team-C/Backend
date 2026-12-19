package com.muldeum.backend.auth;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.muldeum.backend.auth.dto.LoginResponse;
import com.muldeum.backend.auth.service.TokenService;
import com.muldeum.backend.user.entity.User;
import com.muldeum.backend.user.repository.UserRepository;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.test.web.servlet.MockMvc;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
        "auth.jwt.secret=refresh-test-secret-at-least-32-bytes-long",
        "spring.datasource.url=jdbc:h2:mem:refresh-test;MODE=MySQL;DATABASE_TO_LOWER=TRUE",
        "spring.jpa.hibernate.ddl-auto=create-drop", "app.aws.enabled=false",
        "app.withdrawal.retry-enabled=false"
})
@AutoConfigureMockMvc
class RefreshTokenIntegrationTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired UserRepository users;
    @Autowired TokenService tokens;
    @Autowired JwtEncoder encoder;

    @BeforeEach void clear() { users.deleteAll(); }
    private String body(String refresh) throws Exception {
        return json.writeValueAsString(Map.of("refreshToken", refresh));
    }
    private LoginResponse session() {
        User user = users.saveAndFlush(User.local("refreshuser", "unused-hash", "갱신회원"));
        return tokens.issue(user);
    }
    private JsonNode refresh(String token) throws Exception {
        return json.readTree(mvc.perform(post("/api/auth/refresh").contentType(MediaType.APPLICATION_JSON).content(body(token)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString()).path("result");
    }
    private void rejected(String token) throws Exception {
        mvc.perform(post("/api/auth/refresh").contentType(MediaType.APPLICATION_JSON).content(body(token)))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("REFRESH401"));
    }

    @Test void signupAndLoginReturnTokenPairsAndNewLoginRevokesPreviousRefresh() throws Exception {
        String request = "{\"loginId\":\"refreshuser\",\"password\":\"Example1234!\",\"nickname\":\"갱신회원\"}";
        String response = mvc.perform(post("/api/auth/signup").contentType(MediaType.APPLICATION_JSON).content(request))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.result.refreshExpiresIn").value(1209600))
                .andExpect(jsonPath("$.result.refreshToken").isNotEmpty())
                .andReturn().getResponse().getContentAsString();
        JsonNode first = json.readTree(response).path("result");
        String stored = users.findByLoginId("refreshuser").orElseThrow().getRefreshToken();
        assertThat(stored).hasSize(64).isNotEqualTo(first.path("refreshToken").asText());
        String login = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON).content(request))
                .andExpect(status().isOk()).andExpect(jsonPath("$.result.refreshToken").isNotEmpty())
                .andReturn().getResponse().getContentAsString();
        rejected(first.path("refreshToken").asText());
        refresh(json.readTree(login).path("result").path("refreshToken").asText());
    }

    @Test void expiredAccessTokenCanBeReplacedAndOldRefreshCannotBeReused() throws Exception {
        LoginResponse first = session();
        User user = users.findByLoginId("refreshuser").orElseThrow();
        var claims = JwtClaimsSet.builder().issuer("muldeum").subject(user.getId().toString())
                .issuedAt(Instant.now().minusSeconds(7200)).expiresAt(Instant.now().minusSeconds(300)).build();
        String expired = encoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims)).getTokenValue();
        mvc.perform(get("/api/users/me").header("Authorization", "Bearer " + expired)).andExpect(status().isUnauthorized());
        JsonNode next = refresh(first.refreshToken());
        assertThat(next.path("refreshToken").asText()).isNotEqualTo(first.refreshToken());
        mvc.perform(get("/api/users/me").header("Authorization", "Bearer " + next.path("accessToken").asText()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.result.nickname").value("갱신회원"));
        rejected(first.refreshToken());
        refresh(next.path("refreshToken").asText());
    }

    @Test void expiredUnknownAndWithdrawnSessionsCannotRefresh() throws Exception {
        LoginResponse first = session();
        rejected("not-a-refresh-token");
        rejected("999999.unknown-session");
        rejected(first.accessToken());
        User user = users.findByLoginId("refreshuser").orElseThrow();
        user.replaceRefreshToken(user.getRefreshToken(), Instant.now().minusSeconds(1));
        users.saveAndFlush(user);
        rejected(first.refreshToken());
        LoginResponse next = tokens.issue(user);
        user = users.findById(user.getId()).orElseThrow();
        user.requestWithdrawal(); users.saveAndFlush(user);
        rejected(next.refreshToken());
        assertThat(user.getRefreshToken()).isNull();
        users.deleteAll();
        rejected(next.refreshToken());
    }

    @Test void concurrentRefreshConsumesTokenOnlyOnce() throws Exception {
        LoginResponse first = session();
        var executor = Executors.newFixedThreadPool(2);
        try {
            Callable<Integer> call = () -> mvc.perform(post("/api/auth/refresh").contentType(MediaType.APPLICATION_JSON)
                    .content(body(first.refreshToken()))).andReturn().getResponse().getStatus();
            var results = executor.invokeAll(List.of(call, call));
            assertThat(List.of(results.get(0).get(), results.get(1).get())).containsExactlyInAnyOrder(200, 401);
        } finally { executor.shutdownNow(); }
    }

    @Test void logoutRevokesCurrentRefreshButStaleLogoutDoesNotRevokeNewSession() throws Exception {
        LoginResponse first = session(); JsonNode next = refresh(first.refreshToken());
        mvc.perform(post("/api/auth/logout").contentType(MediaType.APPLICATION_JSON).content(body(first.refreshToken())))
                .andExpect(status().isOk()).andExpect(jsonPath("$.result.loggedOut").value(true));
        JsonNode latest = refresh(next.path("refreshToken").asText());
        String refresh = latest.path("refreshToken").asText();
        for (int i = 0; i < 2; i++) {
            mvc.perform(post("/api/auth/logout").contentType(MediaType.APPLICATION_JSON).content(body(refresh)))
                    .andExpect(status().isOk());
        }
        rejected(refresh);
        User user = users.findByLoginId("refreshuser").orElseThrow();
        assertThat(user.getRefreshToken()).isNull();
        assertThat(user.getRefreshTokenExpiresAt()).isNull();
        // 로그아웃은 액세스 JWT 블랙리스트 기능이 아님. 프론트도 두 토큰을 지움.
        mvc.perform(get("/api/users/me").header("Authorization", "Bearer " + latest.path("accessToken").asText()))
                .andExpect(status().isOk());
    }

    @Test void kakaoUserCanRefreshBeforeNicknameAndGetsCurrentNicknameState() throws Exception {
        User user = users.saveAndFlush(User.kakao("123456"));
        LoginResponse first = tokens.issue(user);
        assertThat(first.needsNickname()).isTrue();
        JsonNode next = refresh(first.refreshToken());
        assertThat(next.path("needsNickname").asBoolean()).isTrue();
        user = users.findById(user.getId()).orElseThrow();
        user.setInitialNickname("카카오갱신"); users.saveAndFlush(user);
        JsonNode configured = refresh(next.path("refreshToken").asText());
        assertThat(configured.path("needsNickname").asBoolean()).isFalse();
    }

    @Test void requestValidationAndSwaggerAreAvailableWithoutAccessToken() throws Exception {
        for (String path : List.of("/api/auth/refresh", "/api/auth/logout")) {
            for (String invalid : List.of("{}", "{", body(" "), body("a".repeat(257)))) {
                mvc.perform(post(path).contentType(MediaType.APPLICATION_JSON).content(invalid))
                        .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("COMMON400"));
            }
        }
        mvc.perform(get("/v3/api-docs")).andExpect(status().isOk())
                .andExpect(jsonPath("$.paths['/api/auth/refresh'].post.responses['401']").exists())
                .andExpect(jsonPath("$.paths['/api/auth/logout'].post.responses['200']").exists())
                .andExpect(jsonPath("$.components.schemas.LoginResponse.properties.refreshToken").exists())
                .andExpect(jsonPath("$.components.schemas.LoginResponse.properties.refreshExpiresIn").exists());
        mvc.perform(get("/health")).andExpect(status().isOk());
        mvc.perform(get("/swagger-ui/index.html")).andExpect(status().isOk());
    }
}
