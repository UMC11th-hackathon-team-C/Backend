package com.muldeum.backend.auth.controller;

import com.muldeum.backend.auth.dto.*;
import com.muldeum.backend.auth.service.TokenService;
import com.muldeum.backend.global.response.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/auth")
@SecurityRequirements
public class SessionController {
    private final TokenService tokens;
    public SessionController(TokenService tokens) { this.tokens = tokens; }

    @Operation(summary = "로그인 토큰 갱신", description = "Authorization 헤더 없이 최신 물듦 refreshToken을 본문으로 전달합니다. "
            + "액세스·리프레시 토큰을 모두 교체하므로 응답의 두 토큰을 함께 저장하세요. "
            + "계정당 최신 갱신 세션 1개이며 새 로그인은 이전 갱신 토큰을 무효화합니다. "
            + "기본 리프레시 유효기간은 발급·갱신 시점부터 14일입니다. 만료·재사용·탈퇴 계정은 REFRESH401입니다. "
            + "동시 갱신은 한 번만 요청하고 재시도 루프를 만들지 마세요.")
    @ApiResponses({
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "새 토큰 쌍 및 needsNickname"),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "COMMON400 본문 누락·빈 토큰·길이 초과·잘못된 JSON"),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "REFRESH401 만료·무효·이전 토큰·탈퇴 계정")
    })
    @PostMapping("/refresh")
    public ApiResponse<LoginResponse> refresh(@Valid @RequestBody RefreshTokenRequest request) {
        return ApiResponse.onSuccess(tokens.refresh(request.refreshToken()));
    }

    @Operation(summary = "로그아웃 및 갱신 토큰 폐기", description = "Authorization 없이 refreshToken을 본문으로 전달합니다. "
            + "일치하는 현재 갱신 세션만 폐기하며 이미 폐기된 토큰은 성공으로 응답합니다. "
            + "기존 액세스 JWT는 만료까지 유효하므로 프론트도 두 토큰·사용자 캐시를 지워야 합니다. "
            + "카카오 연결은 해제하지 않습니다. 회원탈퇴는 DELETE /api/users/me를 사용하세요.")
    @ApiResponses({
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "loggedOut=true, 프론트 토큰 삭제"),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "COMMON400 본문 검증 실패")
    })
    @PostMapping("/logout")
    public ApiResponse<LogoutResponse> logout(@Valid @RequestBody RefreshTokenRequest request) {
        tokens.logout(request.refreshToken());
        return ApiResponse.onSuccess(new LogoutResponse(true));
    }
}
