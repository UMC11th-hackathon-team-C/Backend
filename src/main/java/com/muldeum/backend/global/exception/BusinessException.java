package com.muldeum.backend.global.exception;

// 서비스 로직에서 의도적으로 발생시키는 공통 비즈니스 예외
public class BusinessException extends RuntimeException {

    private final ErrorCode errorCode;

    public BusinessException(ErrorCode errorCode) {
        super(errorCode.getMessage());
        this.errorCode = errorCode;
    }

    public ErrorCode getErrorCode() {
        return errorCode;
    }
}