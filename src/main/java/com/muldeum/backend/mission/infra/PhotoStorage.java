package com.muldeum.backend.mission.infra;

// 인증 사진 업로드·삭제 및 조회용 URL(Presigned URL) 변환을 담당하는 저장소 인터페이스
public interface PhotoStorage {

    // 사진을 저장하고 DB에 보관할 객체 키(예: missions/1/101_uuid.jpg) 반환
    String uploadMissionPhoto(Long userId, Long missionId, byte[] imageBytes, String contentType);

    // 저장된 객체 키로 파일 삭제
    void deletePhoto(String storedKey);

    // DB에 저장된 객체 키를 앱에서 열 수 있는 조회용 URL로 변환 (null이면 null 반환)
    String resolvePhotoUrl(String storedKey);
}
