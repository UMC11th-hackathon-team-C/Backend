package com.muldeum.backend.user.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

@Configuration
@EnableScheduling
@ConditionalOnProperty(name = "app.withdrawal.retry-enabled", havingValue = "true", matchIfMissing = true)
public class WithdrawalRetryJob {
    private static final Logger log = LoggerFactory.getLogger(WithdrawalRetryJob.class);
    private final WithdrawalTxService transactions;
    private final WithdrawalService withdrawal;

    public WithdrawalRetryJob(WithdrawalTxService transactions, WithdrawalService withdrawal) {
        this.transactions = transactions;
        this.withdrawal = withdrawal;
    }

    @Scheduled(fixedDelayString = "${app.withdrawal.retry-delay-ms:60000}",
               initialDelayString = "${app.withdrawal.retry-delay-ms:60000}")
    public void retryPending() {
        for (Long id : transactions.pendingIds()) {
            try {
                withdrawal.withdraw(id);
            } catch (RuntimeException error) {
                // 외부 응답·키·회원 개인정보를 로그에 남기지 않음.
                log.warn("회원탈퇴 재처리 실패: userId={}, type={}", id, error.getClass().getSimpleName());
            }
        }
    }
}
