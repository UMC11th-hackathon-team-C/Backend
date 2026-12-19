package com.muldeum.backend.global.config;

import com.muldeum.backend.global.exception.ErrorCode;
import io.swagger.v3.oas.models.Operation;
import io.swagger.v3.oas.models.examples.Example;
import io.swagger.v3.oas.models.media.Content;
import io.swagger.v3.oas.models.media.MediaType;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.LinkedHashMap;
import java.util.Map;

@Configuration
public class AuthOpenApiExamples {
    @Bean
    public OpenApiCustomizer authExamples() {
        return api -> {
            Operation login = api.getPaths().get("/api/auth/kakao").getPost();
            Map<String, Object> loginResult = Map.of("accessToken", "eyJ...물듦_JWT",
                    "tokenType", "Bearer", "expiresIn", 3600, "needsNickname", true,
                    "refreshToken", "1.example-refresh-token", "refreshExpiresIn", 1209600);
            example(login, "200", "첫 가입", envelope(true, "COMMON200", "요청에 성공했습니다.", loginResult));
            error(login, ErrorCode.INVALID_INPUT_VALUE);
            error(login, ErrorCode.INVALID_KAKAO_TOKEN);
            error(login, ErrorCode.KAKAO_UNAVAILABLE);

            Operation signup = api.getPaths().get("/api/auth/signup").getPost();
            Operation localLogin = api.getPaths().get("/api/auth/login").getPost();
            Map<String, Object> localResult = new LinkedHashMap<>(loginResult);
            localResult.put("needsNickname", false);
            example(signup, "201", "가입 및 자동 로그인", envelope(true, "COMMON200", "요청에 성공했습니다.", localResult));
            error(signup, ErrorCode.INVALID_INPUT_VALUE);
            error(signup, ErrorCode.LOGIN_ID_CONFLICT);
            error(signup, ErrorCode.NICKNAME_CONFLICT);
            example(localLogin, "200", "로그인 성공", envelope(true, "COMMON200", "요청에 성공했습니다.", localResult));
            error(localLogin, ErrorCode.INVALID_INPUT_VALUE);
            error(localLogin, ErrorCode.INVALID_LOCAL_CREDENTIALS);
            Operation refresh = api.getPaths().get("/api/auth/refresh").getPost();
            example(refresh, "200", "토큰 교체", envelope(true, "COMMON200", "요청에 성공했습니다.", localResult));
            error(refresh, ErrorCode.INVALID_INPUT_VALUE);
            error(refresh, ErrorCode.INVALID_REFRESH_TOKEN);
            Operation logout = api.getPaths().get("/api/auth/logout").getPost();
            example(logout, "200", "갱신 세션 폐기", envelope(true, "COMMON200", "요청에 성공했습니다.", Map.of("loggedOut", true)));
            error(logout, ErrorCode.INVALID_INPUT_VALUE);
            for (String path : new String[]{"/api/auth/check-login-id", "/api/users/check-nickname"}) {
                Operation check = api.getPaths().get(path).getGet();
                example(check, "200", "사용 가능", envelope(true, "COMMON200", "요청에 성공했습니다.", Map.of("available", true)));
                example(check, "200", "이미 사용 중", envelope(true, "COMMON200", "요청에 성공했습니다.", Map.of("available", false)));
                error(check, ErrorCode.INVALID_INPUT_VALUE);
            }

            Operation profile = api.getPaths().get("/api/users/me").getGet();
            Operation nickname = api.getPaths().get("/api/users/me/nickname").getPatch();
            Map<String, Object> member = Map.of("userId", 1, "nickname", "진저",
                    "verifiedDayCount", 0, "colorCount", 0, "needsNickname", false);
            example(profile, "200", "설정 완료 회원", envelope(true, "COMMON200", "요청에 성공했습니다.", member));
            Map<String, Object> newcomer = new LinkedHashMap<>(member);
            newcomer.put("nickname", null);
            newcomer.put("needsNickname", true);
            example(profile, "200", "닉네임 설정 필요", envelope(true, "COMMON200", "요청에 성공했습니다.", newcomer));
            error(profile, ErrorCode.UNAUTHORIZED);
            example(nickname, "200", "설정 성공", envelope(true, "COMMON200", "요청에 성공했습니다.", member));
            error(nickname, ErrorCode.INVALID_INPUT_VALUE);
            error(nickname, ErrorCode.UNAUTHORIZED);
            error(nickname, ErrorCode.NICKNAME_CONFLICT);
            error(nickname, ErrorCode.NICKNAME_ALREADY_SET);
        };
    }

    private static void error(Operation operation, ErrorCode error) {
        example(operation, String.valueOf(error.getHttpStatus().value()), error.name(),
                envelope(false, error.getCode(), error.getMessage(), null));
    }

    private static Map<String, Object> envelope(boolean success, String code, String message, Object result) {
        Map<String, Object> response = new LinkedHashMap<>();
        response.put("isSuccess", success);
        response.put("code", code);
        response.put("message", message);
        response.put("result", result);
        return response;
    }

    private static void example(Operation operation, String status, String name, Object value) {
        var response = operation.getResponses().get(status);
        if (response.getContent() == null) {
            response.setContent(new Content());
        }
        MediaType media = response.getContent().computeIfAbsent("application/json", key -> new MediaType());
        media.addExamples(name, new Example().value(value));
    }
}
