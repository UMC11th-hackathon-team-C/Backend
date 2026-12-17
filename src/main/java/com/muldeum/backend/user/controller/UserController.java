package com.muldeum.backend.user.controller;

import com.muldeum.backend.global.exception.BusinessException;
import com.muldeum.backend.global.exception.ErrorCode;
import com.muldeum.backend.global.response.ApiResponse;
import com.muldeum.backend.user.dto.NicknameRequest;
import com.muldeum.backend.user.dto.ProfileResponse;
import com.muldeum.backend.user.service.UserService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/users/me")
public class UserController {
    private final UserService service;

    public UserController(UserService service) {
        this.service = service;
    }

    @Operation(summary = "내 정보 조회 및 자동 로그인 확인",
            description = "저장된 물듦 JWT로 호출합니다. needsNickname=true이면 닉네임 설정 화면으로 이동합니다.")
    @ApiResponses({
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "프로필 및 인증일·도감 개수"),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "COMMON401 토큰 없음·만료·변조·탈퇴 계정")
    })
    @GetMapping
    public ApiResponse<ProfileResponse> profile(@AuthenticationPrincipal Jwt jwt) {
        return ApiResponse.onSuccess(service.profile(userId(jwt)));
    }

    @Operation(summary = "카카오 가입 후 최초 닉네임 설정",
            description = "2~10자, 앞뒤 공백 불가, 중복 불가. 같은 값으로 재시도하면 성공하며 기존 닉네임 변경은 제공하지 않습니다.")
    @ApiResponses({
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "프로필 반환, needsNickname=false"),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "COMMON400 닉네임 검증 실패"),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "COMMON401 인증 실패"),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "409", description = "USER409 중복 또는 USER410 이미 설정 완료")
    })
    @PatchMapping("/nickname")
    public ApiResponse<ProfileResponse> nickname(@AuthenticationPrincipal Jwt jwt,
                                               @Valid @RequestBody NicknameRequest request) {
        return ApiResponse.onSuccess(service.setNickname(userId(jwt), request.nickname()));
    }

    private Long userId(Jwt jwt) {
        try {
            return Long.valueOf(jwt.getSubject());
        } catch (NumberFormatException e) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED);
        }
    }
}
