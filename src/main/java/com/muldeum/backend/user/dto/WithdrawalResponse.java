package com.muldeum.backend.user.dto;

import io.swagger.v3.oas.annotations.media.Schema;

public record WithdrawalResponse(@Schema(description = "회원 및 관련 데이터 삭제 완료", example = "true") boolean withdrawn) {
}
