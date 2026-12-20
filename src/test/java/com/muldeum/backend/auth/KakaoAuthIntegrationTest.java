package com.muldeum.backend.auth;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.muldeum.backend.auth.service.AuthService;
import com.muldeum.backend.user.entity.User;
import com.muldeum.backend.user.repository.UserRepository;
import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
        "auth.jwt.secret=integration-test-only-secret-at-least-32-bytes",
        "auth.kakao.app-id=1234",
        "spring.jpa.hibernate.ddl-auto=create-drop"
})
@AutoConfigureMockMvc
class KakaoAuthIntegrationTest {
    private static final HttpServer KAKAO = startKakao();

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired UserRepository users;
    @Autowired AuthService auth;
    @Autowired JwtEncoder encoder;

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("auth.kakao.base-url", () -> "http://127.0.0.1:" + KAKAO.getAddress().getPort());
    }

    private static HttpServer startKakao() {
        try {
            HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            server.createContext("/", exchange -> {
                String token = exchange.getRequestHeaders().getFirst("Authorization");
                int status = 200;
                String body;
                if ("Bearer invalid".equals(token)) {
                    status = 401;
                    body = "{\"code\":-401}";
                } else if ("Bearer unavailable".equals(token)) {
                    status = 500;
                    body = "{\"code\":-1}";
                } else if (exchange.getRequestURI().getPath().contains("access_token_info")) {
                    int app = "Bearer wrong-app".equals(token) ? 9999 : 1234;
                    int id = "Bearer second".equals(token) ? 200 : 100;
                    int expires = "Bearer expired".equals(token) ? 0 : 3600;
                    body = "{\"id\":" + id + ",\"app_id\":" + app + ",\"expires_in\":" + expires + "}";
                } else {
                    int id = "Bearer second".equals(token) || "Bearer mismatched".equals(token) ? 200 : 100;
                    body = "{\"id\":" + id + "}";
                }
                byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().set("Content-Type", "application/json");
                exchange.sendResponseHeaders(status, bytes.length);
                exchange.getResponseBody().write(bytes);
                exchange.close();
            });
            server.start();
            return server;
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    @AfterAll
    static void stopKakao() {
        KAKAO.stop(0);
    }

    @BeforeEach
    void reset() {
        users.deleteAll();
    }

    private String login(String token) throws Exception {
        String response = mvc.perform(post("/api/auth/kakao").contentType("application/json")
                        .content(json.writeValueAsString(java.util.Map.of("kakaoAccessToken", token))))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return json.readTree(response).path("result").path("accessToken").asText();
    }

    @Test
    void signupNicknameLoginAndStoredTokenProfile() throws Exception {
        String token = login("valid");
        mvc.perform(get("/api/users/me").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk()).andExpect(jsonPath("$.result.needsNickname").value(true))
                .andExpect(jsonPath("$.result.verifiedDayCount").value(0))
                .andExpect(jsonPath("$.result.colorCount").value(0));
        mvc.perform(get("/api/protected-example").header("Authorization", "Bearer " + token))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("USER403"));
        mvc.perform(patch("/api/users/me/nickname").header("Authorization", "Bearer " + token)
                        .contentType("application/json").content("{\"nickname\":\"진저\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.result.needsNickname").value(false));
        String returning = login("valid");
        mvc.perform(get("/api/users/me").header("Authorization", "Bearer " + returning))
                .andExpect(status().isOk()).andExpect(jsonPath("$.result.nickname").value("진저"));
        assertThat(users.count()).isEqualTo(1);
        assertThat(users.findByKakaoId("100").orElseThrow().getLoginType().name()).isEqualTo("KAKAO");
    }

    @Test
    void rejectsInvalidAppExpiredTokenAndMismatchedUser() throws Exception {
        for (String token : List.of("wrong-app", "invalid", "expired", "mismatched")) {
            mvc.perform(post("/api/auth/kakao").contentType("application/json")
                            .content(json.writeValueAsString(java.util.Map.of("kakaoAccessToken", token))))
                    .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("AUTH401"));
        }
        assertThat(users.count()).isZero();
    }

    @Test
    void kakaoFailureIsRetryable() throws Exception {
        mvc.perform(post("/api/auth/kakao").contentType("application/json")
                        .content("{\"kakaoAccessToken\":\"unavailable\"}"))
                .andExpect(status().isServiceUnavailable()).andExpect(jsonPath("$.code").value("AUTH503"));
        assertThat(users.count()).isZero();
    }

    @Test
    void validatesInputAndRequiresServiceToken() throws Exception {
        mvc.perform(post("/api/auth/kakao").contentType("application/json").content("{}"))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/auth/kakao").contentType("application/json").content("{"))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/api/users/me")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/users/me").header("Authorization", "Bearer forged"))
                .andExpect(status().isUnauthorized());
        String token = login("valid");
        mvc.perform(patch("/api/users/me/nickname").header("Authorization", "Bearer " + token)
                        .contentType("application/json").content("{\"nickname\":\"abcdefg\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void enforcesNicknameUniquenessAndRetry() throws Exception {
        String first = login("valid");
        String second = login("second");
        for (int i = 0; i < 2; i++) {
            mvc.perform(patch("/api/users/me/nickname").header("Authorization", "Bearer " + first)
                            .contentType("application/json").content("{\"nickname\":\"진저\"}"))
                    .andExpect(status().isOk());
        }
        mvc.perform(patch("/api/users/me/nickname").header("Authorization", "Bearer " + second)
                        .contentType("application/json").content("{\"nickname\":\"진저\"}"))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("USER409"));
        mvc.perform(patch("/api/users/me/nickname").header("Authorization", "Bearer " + first)
                        .contentType("application/json").content("{\"nickname\":\"환환\"}"))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("USER410"));
    }

    @Test
    void rejectsExpiredServiceTokenAndDeletedUser() throws Exception {
        String valid = login("valid");
        User user = users.findByKakaoId("100").orElseThrow();
        JwtClaimsSet claims = JwtClaimsSet.builder().issuer("muldeum").subject(user.getId().toString())
                .issuedAt(Instant.now().minusSeconds(600)).expiresAt(Instant.now().minusSeconds(300)).build();
        String expired = encoder.encode(JwtEncoderParameters.from(
                JwsHeader.with(MacAlgorithm.HS256).build(), claims)).getTokenValue();
        mvc.perform(get("/api/users/me").header("Authorization", "Bearer " + expired))
                .andExpect(status().isUnauthorized());
        users.deleteAll();
        mvc.perform(get("/api/users/me").header("Authorization", "Bearer " + valid))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void concurrentFirstLoginCreatesOneUser() throws Exception {
        var executor = Executors.newFixedThreadPool(2);
        try {
            Callable<String> login = () -> auth.login("valid").accessToken();
            var results = executor.invokeAll(List.of(login, login));
            for (var result : results) {
                assertThat(result.get()).isNotBlank();
            }
            assertThat(users.count()).isEqualTo(1);
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void healthAndSwaggerStayPublic() throws Exception {
        mvc.perform(get("/health")).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("ok"));
        mvc.perform(get("/swagger-ui/index.html")).andExpect(status().isOk());
        mvc.perform(get("/v3/api-docs")).andExpect(status().isOk())
                .andExpect(jsonPath("$.paths['/api/auth/kakao'].post").exists())
                .andExpect(jsonPath("$.paths['/api/users/me'].get").exists())
                .andExpect(jsonPath("$.paths['/api/auth/kakao'].post.responses['401'].content['application/json'].examples.AUTH401").doesNotExist())
                .andExpect(jsonPath("$.paths['/api/auth/kakao'].post.responses['401'].content['application/json'].examples.INVALID_KAKAO_TOKEN.value.code").value("AUTH401"));
    }
}
