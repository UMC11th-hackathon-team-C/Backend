package com.muldeum.backend.global.exception;

import org.springframework.http.HttpStatus;

// 도메인별 에러 상태와 메시지를 한곳에서 관리하는 열거형
public enum ErrorCode {

    INVALID_INPUT_VALUE(HttpStatus.BAD_REQUEST, "COMMON400", "잘못된 요청 값입니다."),
    UNAUTHORIZED(HttpStatus.UNAUTHORIZED, "COMMON401", "인증이 필요합니다."),
    NOT_FOUND(HttpStatus.NOT_FOUND, "COMMON404", "요청한 리소스를 찾을 수 없습니다."),
    INTERNAL_SERVER_ERROR(HttpStatus.INTERNAL_SERVER_ERROR, "COMMON500", "서버 내부 오류가 발생했습니다."),
    INVALID_LOCAL_CREDENTIALS(HttpStatus.UNAUTHORIZED, "LOCAL401", "아이디 또는 비밀번호가 맞지 않아요"),
    INVALID_REFRESH_TOKEN(HttpStatus.UNAUTHORIZED, "REFRESH401", "로그인 유지 기간이 만료됐거나 유효하지 않습니다. 다시 로그인해 주세요."),
    LOGIN_ID_CONFLICT(HttpStatus.CONFLICT, "AUTH409", "이미 사용 중이에요"),
    INVALID_KAKAO_TOKEN(HttpStatus.UNAUTHORIZED, "AUTH401", "카카오 인증이 유효하지 않습니다."),
    KAKAO_UNAVAILABLE(HttpStatus.SERVICE_UNAVAILABLE, "AUTH503", "카카오 로그인에 연결할 수 없습니다. 잠시 후 다시 시도해 주세요."),
    KAKAO_UNLINK_UNAVAILABLE(HttpStatus.SERVICE_UNAVAILABLE, "USER503", "카카오 연결 해제에 실패했습니다. 잠시 후 다시 시도해 주세요."),
    NICKNAME_REQUIRED(HttpStatus.FORBIDDEN, "USER403", "닉네임 설정을 완료해 주세요."),
    NICKNAME_CONFLICT(HttpStatus.CONFLICT, "USER409", "이미 사용 중이에요"),
    NICKNAME_ALREADY_SET(HttpStatus.CONFLICT, "USER410", "닉네임 설정이 이미 완료됐습니다."),
    MISSION_ALREADY_VERIFIED(HttpStatus.CONFLICT, "MISSION409", "오늘의 색상 인증을 이미 완료했습니다."),
    PHOTO_NOT_FOUND(HttpStatus.NOT_FOUND, "COLLECTION404", "삭제할 인증 사진이 없습니다."),
    COLOR_NOT_OWNED(HttpStatus.BAD_REQUEST, "COLOR400", "보유하지 않은 색상은 조합할 수 없습니다."),
    MIX_CHANCE_EXHAUSTED(HttpStatus.BAD_REQUEST, "COLOR401", "사용 가능한 색 조합 기회가 없습니다."),
    MIX_DAILY_LIMIT_EXCEEDED(HttpStatus.CONFLICT, "COLOR409", "색 조합은 하루에 한 번만 가능합니다."),
    EXTERNAL_AWS_ERROR(HttpStatus.SERVICE_UNAVAILABLE, "AWS503", "이미지 분석 또는 저장소 연동 중 오류가 발생했습니다.");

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
