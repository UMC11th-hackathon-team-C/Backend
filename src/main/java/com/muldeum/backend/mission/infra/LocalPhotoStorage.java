package com.muldeum.backend.mission.infra;

import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

// 로컬 PC 테스트용 가상 사진 저장소 (실제 S3 호출 없음)
@Component
@ConditionalOnProperty(name = "app.aws.enabled", havingValue = "false", matchIfMissing = true)
public class LocalPhotoStorage implements PhotoStorage {

    @Override
    public String uploadMissionPhoto(Long userId, Long missionId, byte[] imageBytes, String contentType) {
        String ext = "image/png".equalsIgnoreCase(contentType) ? "png" : "jpg";
        return "missions/" + userId + "/" + missionId + "_" + UUID.randomUUID() + "." + ext;
    }

    @Override
    public void deletePhoto(String storedKey) {
        // 로컬 환경에서는 실제 외부 파일이 없으므로 별도 삭제 생략
    }

    @Override
    public String resolvePhotoUrl(String storedKey) {
        if (storedKey == null || storedKey.isBlank()) {
            return null;
        }
        if (storedKey.startsWith("http://") || storedKey.startsWith("https://")) {
            return storedKey;
        }
        return "https://local-mock.muldeum.local/" + storedKey;
    }
}
