package com.muldeum.backend.user.controller;

import com.muldeum.backend.auth.dto.AvailabilityResponse;
import com.muldeum.backend.global.response.ApiResponse;
import com.muldeum.backend.user.dto.NicknameRequest;
import com.muldeum.backend.user.service.UserService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import jakarta.validation.Valid;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.web.bind.annotation.*;

@RestController
public class NicknameAvailabilityController {
    private final UserService users;

    public NicknameAvailabilityController(UserService users) {
        this.users = users;
    }

    @Operation(summary = "닉네임 중복 확인", description = "자체 가입 및 카카오 최초 닉네임 설정에서 공통 사용합니다. 저장 시 다시 검사합니다.")
    @SecurityRequirements
    @ApiResponses({
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "사용 가능 여부"),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "COMMON400 필수 쿼리 누락 또는 형식 오류")
    })
    @GetMapping("/api/users/check-nickname")
    public ApiResponse<AvailabilityResponse> checkNickname(@Valid @ParameterObject @ModelAttribute NicknameRequest query) {
        return ApiResponse.onSuccess(new AvailabilityResponse(users.nicknameAvailable(query.nickname())));
    }
}
