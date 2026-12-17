package com.muldeum.backend.auth.controller;

import com.muldeum.backend.auth.dto.*;
import com.muldeum.backend.auth.service.LocalAuthService;
import com.muldeum.backend.global.response.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import jakarta.validation.Valid;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/auth")
@SecurityRequirements
public class LocalAuthController {
    private final LocalAuthService service;

    public LocalAuthController(LocalAuthService service) {
        this.service = service;
    }

    @Operation(summary = "자체 회원가입 및 자동 로그인", description = "이메일이 아닌 아이디로 가입합니다. 닉네임 설정을 함께 완료하고 물듦 JWT를 발급합니다.")
    @ApiResponses({
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "201", description = "회원 생성 및 JWT 발급"),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "COMMON400 입력 검증 실패·잘못된 JSON"),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "409", description = "AUTH409 아이디 중복 또는 USER409 닉네임 중복")
    })
    @PostMapping("/signup")
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<LoginResponse> signup(@Valid @RequestBody LocalSignupRequest request) {
        return ApiResponse.onSuccess(service.signup(request));
    }

    @Operation(summary = "자체 로그인", description = "아이디는 대소문자를 구분하지 않습니다. 아이디 없음·비밀번호 불일치는 같은 LOCAL401 오류입니다.")
    @ApiResponses({
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "물듦 JWT 발급"),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "COMMON400 입력 검증 실패·잘못된 JSON"),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "LOCAL401 아이디 또는 비밀번호 불일치")
    })
    @PostMapping("/login")
    public ApiResponse<LoginResponse> login(@Valid @RequestBody LocalLoginRequest request) {
        return ApiResponse.onSuccess(service.login(request.loginId(), request.password()));
    }

    @Operation(summary = "아이디 중복 확인", description = "사용 가능 여부를 반환합니다. 회원가입 시 최종 중복 검사를 다시 수행합니다.")
    @ApiResponses({
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "사용 가능 여부"),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "COMMON400 필수 쿼리 누락 또는 형식 오류")
    })
    @GetMapping("/check-login-id")
    public ApiResponse<AvailabilityResponse> checkLoginId(@Valid @ParameterObject @ModelAttribute LoginIdQuery query) {
        return ApiResponse.onSuccess(new AvailabilityResponse(service.loginIdAvailable(query.loginId())));
    }
}
