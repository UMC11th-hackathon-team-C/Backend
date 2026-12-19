package com.muldeum.backend.user.controller;

import com.muldeum.backend.global.exception.BusinessException;
import com.muldeum.backend.global.exception.ErrorCode;
import com.muldeum.backend.global.response.ApiResponse;
import com.muldeum.backend.user.dto.NicknameRequest;
import com.muldeum.backend.user.dto.ProfileResponse;
import com.muldeum.backend.user.service.UserService;
import com.muldeum.backend.user.service.WithdrawalService;
import com.muldeum.backend.user.dto.WithdrawalResponse;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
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
    private final WithdrawalService withdrawal;

    public UserController(UserService service, WithdrawalService withdrawal) {
        this.service = service;
        this.withdrawal = withdrawal;
    }

    @Operation(summary = "회원탈퇴 (복구 불가)", description = "물듦 JWT로 본인 계정만 탈퇴합니다. 요청 본문·회원 ID는 받지 않습니다. "
            + "회원·일별 미션·도감 및 연결된 S3 사진을 삭제하고 카카오 회원은 연결도 해제합니다. "
            + "확인 다이얼로그에서 동의한 뒤 호출하세요. 처리 시작 후 취소·일반 API 사용은 불가합니다. "
            + "외부 연동 실패 시 503이며 서버가 정리를 재시도하므로 일부 사진이 이미 삭제됐을 수 있습니다. "
            + "200 응답은 모든 정리 완료를 의미합니다. 프론트는 저장된 물듦 토큰·카카오 SDK 토큰 및 사용자 캐시를 지우고 로그인 화면으로 이동합니다. "
            + "카카오톡 계정 자체를 삭제하는 기능은 아닙니다.")
    @ApiResponses({
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "탈퇴 완료", content = @Content(mediaType = "application/json", examples = @ExampleObject(value = "{\"isSuccess\":true,\"code\":\"COMMON200\",\"message\":\"요청에 성공했습니다.\",\"result\":{\"withdrawn\":true}}"))),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "토큰 없음·만료·삭제 완료된 계정", content = @Content(mediaType = "application/json", examples = @ExampleObject(value = "{\"isSuccess\":false,\"code\":\"COMMON401\",\"message\":\"인증이 필요합니다.\",\"result\":null}"))),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "503", description = "AWS503 사진 삭제 실패 또는 USER503 카카오 연결 해제 실패·설정 누락", content = @Content(mediaType = "application/json", examples = {
            @ExampleObject(name = "S3 삭제 실패", value = "{\"isSuccess\":false,\"code\":\"AWS503\",\"message\":\"이미지 분석 또는 저장소 연동 중 오류가 발생했습니다.\",\"result\":null}"),
            @ExampleObject(name = "카카오 연결 해제 실패", value = "{\"isSuccess\":false,\"code\":\"USER503\",\"message\":\"카카오 연결 해제에 실패했습니다. 잠시 후 다시 시도해 주세요.\",\"result\":null}")
        })),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "500", description = "COMMON500 DB 처리 실패. 처리 상태가 남아 있으면 서버가 정리를 재시도")
    })
    @DeleteMapping
    public ApiResponse<WithdrawalResponse> withdraw(@AuthenticationPrincipal Jwt jwt) {
        withdrawal.withdraw(userId(jwt));
        return ApiResponse.onSuccess(new WithdrawalResponse(true));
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
