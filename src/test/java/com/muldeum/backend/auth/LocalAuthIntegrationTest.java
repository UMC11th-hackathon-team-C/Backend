package com.muldeum.backend.auth;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.muldeum.backend.user.entity.LoginType;
import com.muldeum.backend.user.entity.User;
import com.muldeum.backend.user.repository.UserRepository;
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
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
        "auth.jwt.secret=local-auth-test-secret-at-least-32-bytes-long",
        "spring.datasource.url=jdbc:h2:mem:local-auth-test;MODE=MySQL;DATABASE_TO_LOWER=TRUE",
        "spring.jpa.hibernate.ddl-auto=create-drop"
})
@AutoConfigureMockMvc
class LocalAuthIntegrationTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper mapper;
    @Autowired UserRepository users;
    @Autowired PasswordEncoder passwords;
    @Autowired com.muldeum.backend.auth.service.TokenService tokens;

    @BeforeEach
    void clear() {
        users.deleteAll();
    }

    private String body(String id, String password, String nickname) throws Exception {
        return mapper.writeValueAsString(Map.of("loginId", id, "password", password, "nickname", nickname));
    }

    private JsonNode signup(String id, String nickname) throws Exception {
        String response = mvc.perform(post("/api/auth/signup").contentType(MediaType.APPLICATION_JSON)
                        .content(body(id, "Example1234!", nickname)))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.result.needsNickname").value(false))
                .andReturn().getResponse().getContentAsString();
        return mapper.readTree(response).path("result");
    }

    @Test
    void signupIssuesUsableTokenAndHashesPassword() throws Exception {
        String token = signup("Ginger", "진저").path("accessToken").asText();
        mvc.perform(get("/api/users/me").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk()).andExpect(jsonPath("$.result.nickname").value("진저"))
                .andExpect(jsonPath("$.result.needsNickname").value(false))
                .andExpect(jsonPath("$.result.password").doesNotExist());
        User user = users.findByLoginId("ginger").orElseThrow();
        assertThat(user.getLoginType()).isEqualTo(LoginType.LOCAL);
        assertThat(user.getKakaoId()).isNull();
        assertThat(user.getPassword()).isNotEqualTo("Example1234!");
        assertThat(passwords.matches("Example1234!", user.getPassword())).isTrue();
        assertThat(users.count()).isEqualTo(1);
    }

    @Test
    void loginIsCaseInsensitiveForIdButNotPassword() throws Exception {
        signup("ginger", "진저");
        String response = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"loginId\":\"GINGER\",\"password\":\"Example1234!\"}"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String token = mapper.readTree(response).path("result").path("accessToken").asText();
        mvc.perform(get("/api/users/me").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk()).andExpect(jsonPath("$.result.userId").value(users.findByLoginId("ginger").orElseThrow().getId()));
        for (String request : List.of(
                "{\"loginId\":\"ginger\",\"password\":\"example1234!\"}",
                "{\"loginId\":\"unknown\",\"password\":\"Example1234!\"}")) {
            mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON).content(request))
                    .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("LOCAL401"))
                    .andExpect(jsonPath("$.message").value("아이디 또는 비밀번호가 맞지 않아요"));
        }
    }

    @Test
    void publicAvailabilityAndDuplicateChecks() throws Exception {
        mvc.perform(get("/api/auth/check-login-id").param("loginId", "Ginger"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.result.available").value(true));
        signup("ginger", "진저");
        mvc.perform(get("/api/auth/check-login-id").param("loginId", "GINGER"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.result.available").value(false));
        mvc.perform(get("/api/users/check-nickname").param("nickname", "진저"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.result.available").value(false));
        mvc.perform(get("/api/users/check-nickname").param("nickname", "환이"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.result.available").value(true));
        mvc.perform(post("/api/auth/signup").contentType(MediaType.APPLICATION_JSON).content(body("GINGER", "Example1234!", "다른이름")))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("AUTH409"));
        mvc.perform(post("/api/auth/signup").contentType(MediaType.APPLICATION_JSON).content(body("hwan", "Example1234!", "진저")))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("USER409"));
        assertThat(users.count()).isEqualTo(1);
    }

    @Test
    void validatesQueriesJsonAndSignupBoundaries() throws Exception {
        for (String path : List.of("/api/auth/check-login-id", "/api/users/check-nickname")) {
            mvc.perform(get(path)).andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("COMMON400"));
        }
        mvc.perform(get("/api/auth/check-login-id").param("loginId", "a@b.com"))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/api/users/check-nickname").param("nickname", " 앞공백"))
                .andExpect(status().isBadRequest());
        for (String invalid : List.of(body("abc", "Example1234!", "진저"),
                body("a".repeat(21), "Example1234!", "진저"), body("ginger", "12345678", "진저"),
                body("ginger", "abcdefgh", "진저"), body("ginger", "한글Ab12345", "진저"),
                body("ginger", "Ab1     ", "진저"), body("ginger", "Ab1" + "x".repeat(62), "진저"),
                body("ginger", "Ab123456", ""), "{}", "{")) {
            mvc.perform(post("/api/auth/signup").contentType(MediaType.APPLICATION_JSON).content(invalid))
                    .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("COMMON400"));
        }
        assertThat(users.count()).isZero();
        mvc.perform(post("/api/auth/signup").contentType(MediaType.APPLICATION_JSON)
                        .content(body("a".repeat(20), "Ab1" + "x".repeat(61), "가나다라마바")))
                .andExpect(status().isCreated());
        mvc.perform(post("/api/auth/signup").contentType(MediaType.APPLICATION_JSON)
                        .content(body("abcd", "Ab123456", "진")))
                .andExpect(status().isCreated());
    }

    @Test
    void signupAndAvailabilityRejectIdsOutsideNewPolicy() throws Exception {
        for (String id : List.of("abc", "a".repeat(21), "test_user", "test-user", "test user", "한글아이디")) {
            mvc.perform(get("/api/auth/check-login-id").param("loginId", id))
                    .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("COMMON400"));
            mvc.perform(post("/api/auth/signup").contentType(MediaType.APPLICATION_JSON)
                            .content(body(id, "Example1234!", "테스트")))
                    .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("COMMON400"));
        }
        for (String id : List.of("Ab12", "Ab12".repeat(5))) {
            mvc.perform(get("/api/auth/check-login-id").param("loginId", id))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.result.available").value(true));
        }
        assertThat(users.count()).isZero();
    }

    @Test
    void existingAccountsOutsideNewSignupPolicyCanStillLogin() throws Exception {
        for (String id : List.of("hwan_mix_legacy", "legacy-user", "a".repeat(50))) {
            User user = users.saveAndFlush(User.local(id, passwords.encode("Example1234!"), "기존회원"));
            String response = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                            .content(body(id.toUpperCase(java.util.Locale.ROOT), "Example1234!", "기존회원")))
                    .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
            String token = mapper.readTree(response).path("result").path("accessToken").asText();
            mvc.perform(get("/api/users/me").header("Authorization", "Bearer " + token))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.result.userId").value(user.getId()));
            users.deleteAll();
        }
    }

    @Test
    void nicknameCheckAndInitialSettingAcceptOneAndSixCharacters() throws Exception {
        for (String nickname : List.of("강", "가나다라마바")) {
            mvc.perform(get("/api/users/check-nickname").param("nickname", nickname))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.result.available").value(true));
            User user = users.saveAndFlush(User.kakao("nickname-" + nickname.length()));
            String token = tokens.issue(user).accessToken();
            mvc.perform(patch("/api/users/me/nickname").header("Authorization", "Bearer " + token)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(mapper.writeValueAsString(Map.of("nickname", nickname))))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.result.nickname").value(nickname));
            mvc.perform(get("/api/users/check-nickname").param("nickname", nickname))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.result.available").value(false));
        }
    }

    @Test
    void allNicknameInputsRejectEmptySevenCharactersAndOuterWhitespace() throws Exception {
        User user = users.saveAndFlush(User.kakao("nickname-invalid"));
        String token = tokens.issue(user).accessToken();
        for (String nickname : List.of("", " ", "가나다라마바사", " 가", "가 ")) {
            mvc.perform(get("/api/users/check-nickname").param("nickname", nickname))
                    .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("COMMON400"));
            mvc.perform(post("/api/auth/signup").contentType(MediaType.APPLICATION_JSON)
                            .content(body("newuser", "Example1234!", nickname)))
                    .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("COMMON400"));
            mvc.perform(patch("/api/users/me/nickname").header("Authorization", "Bearer " + token)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(mapper.writeValueAsString(Map.of("nickname", nickname))))
                    .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("COMMON400"));
        }
        assertThat(users.findById(user.getId()).orElseThrow().getNickname()).isNull();
    }

    @Test
    void existingLongNicknameStillAllowsLoginAndProfile() throws Exception {
        String nickname = "가".repeat(7);
        User user = users.saveAndFlush(User.local("legacyuser", passwords.encode("Example1234!"), nickname));
        String response = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(body("legacyuser", "Example1234!", nickname)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String token = mapper.readTree(response).path("result").path("accessToken").asText();
        mvc.perform(get("/api/users/me").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk()).andExpect(jsonPath("$.result.nickname").value(nickname));
        assertThat(users.findById(user.getId()).orElseThrow().getNickname()).isEqualTo(nickname);
    }

    @Test
    void nicknameIsSharedWithKakaoAccounts() throws Exception {
        User kakao = User.kakao("12345");
        kakao.setInitialNickname("카카오");
        users.saveAndFlush(kakao);
        mvc.perform(post("/api/auth/signup").contentType(MediaType.APPLICATION_JSON)
                        .content(body("localuser", "Example1234!", "카카오")))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("USER409"));
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"loginId\":\"12345\",\"password\":\"Example1234!\"}"))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("LOCAL401"));
    }

    @Test
    void concurrentSignupReturnsOneCreatedAndOneConflict() throws Exception {
        var executor = Executors.newFixedThreadPool(2);
        try {
            Callable<Integer> request = () -> mvc.perform(post("/api/auth/signup").contentType(MediaType.APPLICATION_JSON)
                    .content(body("ginger", "Example1234!", "진저"))).andReturn().getResponse().getStatus();
            var responses = executor.invokeAll(List.of(request, request));
            assertThat(List.of(responses.get(0).get(), responses.get(1).get())).containsExactlyInAnyOrder(201, 409);
            assertThat(users.count()).isEqualTo(1);
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void swaggerDescribesPublicLocalEndpointsAndErrorExamples() throws Exception {
        mvc.perform(get("/v3/api-docs")).andExpect(status().isOk())
                .andExpect(jsonPath("$.servers.length()").value(1))
                .andExpect(jsonPath("$.servers[0].url").value("/"))
                .andExpect(jsonPath("$.paths['/api/auth/signup'].post.responses['201']").exists())
                .andExpect(jsonPath("$.paths['/api/auth/signup'].post.responses['409'].content['application/json'].examples.LOGIN_ID_CONFLICT.value.code").value("AUTH409"))
                .andExpect(jsonPath("$.paths['/api/auth/login'].post.responses['401'].content['application/json'].examples.INVALID_LOCAL_CREDENTIALS.value.code").value("LOCAL401"))
                .andExpect(jsonPath("$.paths['/api/auth/check-login-id'].get.parameters[0].name").value("loginId"));
    }
}
