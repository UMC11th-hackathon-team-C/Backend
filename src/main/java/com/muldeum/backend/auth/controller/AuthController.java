package com.muldeum.backend.auth.controller;

import com.muldeum.backend.auth.dto.KakaoLoginRequest;
import com.muldeum.backend.auth.dto.LoginResponse;
import com.muldeum.backend.auth.service.AuthService;
import com.muldeum.backend.global.response.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
public class AuthController {
    private final AuthService service;

    public AuthController(AuthService service) {
        this.service = service;
    }

    @Operation(summary = "카카오 로그인 및 자동 가입",
            description = "SDK 토큰의 앱 ID·만료·사용자 ID를 검증합니다. needsNickname=true이면 닉네임 설정으로 이동합니다.")
    @SecurityRequirements
    @ApiResponses({
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "서비스 JWT 발급"),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "잘못된 입력 또는 JSON"),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "AUTH401 카카오 토큰 만료·다른 앱·회원번호 불일치"),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "503", description = "AUTH503 카카오 연결 실패 또는 앱 ID 미설정")
    })
    @PostMapping("/kakao")
    public ApiResponse<LoginResponse> login(@Valid @RequestBody KakaoLoginRequest request) {
        return ApiResponse.onSuccess(service.login(request.kakaoAccessToken()));
    }
}
