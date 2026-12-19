package com.muldeum.backend.user.service;

import com.muldeum.backend.auth.service.KakaoClient;
import com.muldeum.backend.mission.infra.PhotoStorage;
import org.springframework.stereotype.Service;

@Service
public class WithdrawalService {
    private final WithdrawalTxService transactions;
    private final PhotoStorage photos;
    private final KakaoClient kakao;

    public WithdrawalService(WithdrawalTxService transactions, PhotoStorage photos, KakaoClient kakao) {
        this.transactions = transactions;
        this.photos = photos;
        this.kakao = kakao;
    }

    // 외부 호출을 DB 트랜잭션 밖에서 처리하고, 모두 성공한 뒤 DB를 최종 삭제.
    public void withdraw(Long userId) {
        var snapshot = transactions.begin(userId);
        for (String key : snapshot.photoKeys()) {
            photos.deletePhoto(key);
        }
        if (snapshot.kakaoId() != null) {
            kakao.unlink(snapshot.kakaoId());
        }
        transactions.complete(userId);
    }
}
