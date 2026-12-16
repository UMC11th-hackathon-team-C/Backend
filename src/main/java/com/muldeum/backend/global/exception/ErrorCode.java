package com.muldeum.backend.global.exception;

import org.springframework.http.HttpStatus;

// 도메인별 에러 상태와 메시지를 한곳에서 관리하는 열거형
public enum ErrorCode {

    INVALID_INPUT_VALUE(HttpStatus.BAD_REQUEST, "COMMON400", "잘못된 요청 값입니다."),
    UNAUTHORIZED(HttpStatus.UNAUTHORIZED, "COMMON401", "인증이 필요합니다."),
    NOT_FOUND(HttpStatus.NOT_FOUND, "COMMON404", "요청한 리소스를 찾을 수 없습니다."),
    INTERNAL_SERVER_ERROR(HttpStatus.INTERNAL_SERVER_ERROR, "COMMON500", "서버 내부 오류가 발생했습니다."),
    INVALID_LOCAL_CREDENTIALS(HttpStatus.UNAUTHORIZED, "LOCAL401", "아이디 또는 비밀번호가 맞지 않아요"),
    LOGIN_ID_CONFLICT(HttpStatus.CONFLICT, "AUTH409", "이미 사용 중이에요"),
    INVALID_KAKAO_TOKEN(HttpStatus.UNAUTHORIZED, "AUTH401", "카카오 인증이 유효하지 않습니다."),
    KAKAO_UNAVAILABLE(HttpStatus.SERVICE_UNAVAILABLE, "AUTH503", "카카오 로그인에 연결할 수 없습니다. 잠시 후 다시 시도해 주세요."),
    NICKNAME_REQUIRED(HttpStatus.FORBIDDEN, "USER403", "닉네임 설정을 완료해 주세요."),
    NICKNAME_CONFLICT(HttpStatus.CONFLICT, "USER409", "이미 사용 중이에요"),
    NICKNAME_ALREADY_SET(HttpStatus.CONFLICT, "USER410", "닉네임 설정이 이미 완료됐습니다.");

    private final HttpStatus httpStatus;
    private final String code;
    private final String message;

    ErrorCode(HttpStatus httpStatus, String code, String message) {
        this.httpStatus = httpStatus;
        this.code = code;
        this.message = message;
    }

    public HttpStatus getHttpStatus() {
        return httpStatus;
    }

    public String getCode() {
        return code;
    }

    public String getMessage() {
        return message;
    }
}
