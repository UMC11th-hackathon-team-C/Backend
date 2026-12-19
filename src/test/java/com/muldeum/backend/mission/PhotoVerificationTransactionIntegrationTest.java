package com.muldeum.backend.mission;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.muldeum.backend.auth.service.TokenService;
import com.muldeum.backend.color.repository.UserColorRepository;
import com.muldeum.backend.global.exception.BusinessException;
import com.muldeum.backend.global.exception.ErrorCode;
import com.muldeum.backend.mission.infra.ColorAnalysisResult;
import com.muldeum.backend.mission.infra.ColorAnalyzer;
import com.muldeum.backend.mission.infra.DominantColor;
import com.muldeum.backend.mission.infra.PhotoStorage;
import com.muldeum.backend.mission.repository.DailyMissionRepository;
import com.muldeum.backend.mission.service.MissionTxService;
import com.muldeum.backend.user.entity.User;
import com.muldeum.backend.user.repository.UserRepository;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.util.List;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
        "auth.jwt.secret=verify-tx-test-secret-at-least-32-bytes-long",
        "spring.datasource.url=jdbc:h2:mem:verify-tx-test;MODE=MySQL;DATABASE_TO_LOWER=TRUE",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "app.aws.enabled=false",
        "spring.jpa.open-in-view=false"
})
@AutoConfigureMockMvc
class PhotoVerificationTransactionIntegrationTest {

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper mapper;
    @Autowired UserRepository users;
    @Autowired UserColorRepository userColors;
    @Autowired DailyMissionRepository missions;
    @Autowired TokenService tokens;

    @MockitoBean ColorAnalyzer colorAnalyzer;
    @MockitoBean PhotoStorage photoStorage;
    @MockitoSpyBean MissionTxService missionTxService;

    private Long userId;
    private String authorization;
    private byte[] validPng;

    @BeforeEach
    void setup() throws Exception {
        missions.deleteAll();
        userColors.deleteAll();
        users.deleteAll();
        reset(colorAnalyzer, photoStorage, missionTxService);

        User user = User.kakao("verify-tx-user");
        user.setInitialNickname("인증검증");
        user = users.saveAndFlush(user);
        userId = user.getId();
        authorization = "Bearer " + tokens.issue(user).accessToken();

        var bytes = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(8, 8, BufferedImage.TYPE_INT_RGB), "png", bytes);
        validPng = bytes.toByteArray();
    }

    private JsonNode fetchTodayMission() throws Exception {
        String json = mvc.perform(get("/api/missions/today").header("Authorization", authorization))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return mapper.readTree(json).path("result");
    }

    private DominantColor toDominant(String hex, double percent) {
        int val = Integer.parseInt(hex.substring(1), 16);
        return new DominantColor(hex, (val >> 16) & 0xFF, (val >> 8) & 0xFF, val & 0xFF, percent);
    }

    private MockMultipartFile pngFile() {
        return new MockMultipartFile("image", "photo.png", "image/png", validPng);
    }

    @Test
    void foregroundMatchRunsOutsideDbTxAndPlacesMatchedColorInFifthSlot() throws Exception {
        JsonNode today = fetchTodayMission();
        long missionId = today.path("missionId").asLong();
        String targetHex = today.path("hexCode").asText();

        // 전체 상위 5개는 모두 무관한 배경색이고, 전경(Foreground)에만 목표 색이 2.5% 존재
        List<DominantColor> bgOnly = List.of(
                toDominant("#111111", 30.0),
                toDominant("#222222", 25.0),
                toDominant("#333333", 20.0),
                toDominant("#444444", 15.0),
                toDominant("#555555", 10.0)
        );
        // 목표 색이 회색 1/2인 경우 배경색과 겹치지 않도록 유채색 배경 사용
        if ("#8E8E96".equalsIgnoreCase(targetHex) || "#E4E4E7".equalsIgnoreCase(targetHex)) {
            bgOnly = List.of(
                    toDominant("#D32F2F", 30.0),
                    toDominant("#1976D2", 25.0),
                    toDominant("#388E3C", 20.0),
                    toDominant("#FBC02D", 15.0),
                    toDominant("#7B1FA2", 10.0)
            );
        }
        List<DominantColor> finalBg = bgOnly;
        String storedKey = "missions/" + userId + "/" + missionId + "_ok.png";

        when(colorAnalyzer.analyze(any())).thenAnswer(inv -> {
            assertThat(TransactionSynchronizationManager.isActualTransactionActive()).isFalse();
            return new ColorAnalysisResult(finalBg, List.of(toDominant(targetHex, 2.5)));
        });
        when(photoStorage.uploadMissionPhoto(eq(userId), eq(missionId), any(), eq("image/png"))).thenAnswer(inv -> {
            assertThat(TransactionSynchronizationManager.isActualTransactionActive()).isFalse();
            return storedKey;
        });
        when(photoStorage.resolvePhotoUrl(storedKey)).thenReturn("https://presigned.example/" + storedKey);

        mvc.perform(multipart("/api/missions/today/verify").file(pngFile()).header("Authorization", authorization))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result.isVerified").value(true))
                .andExpect(jsonPath("$.result.representativeColors.length()").value(5))
                .andExpect(jsonPath("$.result.representativeColors[4]").value(targetHex))
                .andExpect(jsonPath("$.result.matchedIndex").value(5))
                .andExpect(jsonPath("$.result.photoUrl").value("https://presigned.example/" + storedKey));

        var saved = missions.findById(missionId).orElseThrow();
        assertThat(saved.isVerified()).isTrue();
        assertThat(saved.getPhotoUrl()).isEqualTo(storedKey);
        assertThat(userColors.countByUserId(userId)).isEqualTo(1);
    }

    @Test
    void failedVerificationSkipsS3UploadAndAllowsSameDayRetry() throws Exception {
        JsonNode today = fetchTodayMission();
        long missionId = today.path("missionId").asLong();
        String targetHex = today.path("hexCode").asText();
        String wrongHex = "#FFA8A0".equalsIgnoreCase(targetHex) ? "#1E3A8A" : "#D32F2F";

        // 1차 실패 -> S3 업로드 호출 없음, DB 미인증 유지
        when(colorAnalyzer.analyze(any()))
                .thenReturn(new ColorAnalysisResult(List.of(toDominant(wrongHex, 90.0)), List.of()))
                .thenReturn(new ColorAnalysisResult(List.of(toDominant(targetHex, 30.0)), List.of()));
        String storedKey = "missions/" + userId + "/" + missionId + "_retry.png";
        when(photoStorage.uploadMissionPhoto(eq(userId), eq(missionId), any(), eq("image/png")))
                .thenReturn(storedKey);
        when(photoStorage.resolvePhotoUrl(storedKey)).thenReturn("https://presigned.example/" + storedKey);

        mvc.perform(multipart("/api/missions/today/verify").file(pngFile()).header("Authorization", authorization))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result.isVerified").value(false))
                .andExpect(jsonPath("$.result.photoUrl").isEmpty());
        verify(photoStorage, never()).uploadMissionPhoto(any(), any(), any(), any());
        assertThat(missions.findById(missionId).orElseThrow().isVerified()).isFalse();

        // 2차 재시도 -> 성공
        mvc.perform(multipart("/api/missions/today/verify").file(pngFile()).header("Authorization", authorization))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result.isVerified").value(true));
        verify(photoStorage, times(1)).uploadMissionPhoto(eq(userId), eq(missionId), any(), eq("image/png"));
    }

    @Test
    void s3UploadFailureReturns503KeepsDbUnverifiedAndAllowsRetry() throws Exception {
        JsonNode today = fetchTodayMission();
        long missionId = today.path("missionId").asLong();
        String targetHex = today.path("hexCode").asText();
        String storedKey = "missions/" + userId + "/" + missionId + "_s3retry.png";

        when(colorAnalyzer.analyze(any()))
                .thenReturn(new ColorAnalysisResult(List.of(toDominant(targetHex, 30.0)), List.of()));
        when(photoStorage.uploadMissionPhoto(eq(userId), eq(missionId), any(), eq("image/png")))
                .thenThrow(new BusinessException(ErrorCode.EXTERNAL_AWS_ERROR))
                .thenReturn(storedKey);
        when(photoStorage.resolvePhotoUrl(storedKey)).thenReturn("https://presigned.example/" + storedKey);

        mvc.perform(multipart("/api/missions/today/verify").file(pngFile()).header("Authorization", authorization))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.code").value("AWS503"));
        assertThat(missions.findById(missionId).orElseThrow().isVerified()).isFalse();
        assertThat(userColors.countByUserId(userId)).isEqualTo(0);

        mvc.perform(multipart("/api/missions/today/verify").file(pngFile()).header("Authorization", authorization))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result.isVerified").value(true));
    }

    @Test
    void dbWriteFailureAfterS3UploadTriggersCompensationDeleteAndAllowsRetry() throws Exception {
        JsonNode today = fetchTodayMission();
        long missionId = today.path("missionId").asLong();
        String targetHex = today.path("hexCode").asText();
        String orphanKey = "missions/" + userId + "/" + missionId + "_orphan.png";
        String okKey = "missions/" + userId + "/" + missionId + "_ok.png";

        when(colorAnalyzer.analyze(any()))
                .thenReturn(new ColorAnalysisResult(List.of(toDominant(targetHex, 30.0)), List.of()));
        when(photoStorage.uploadMissionPhoto(eq(userId), eq(missionId), any(), eq("image/png")))
                .thenReturn(orphanKey)
                .thenReturn(okKey);
        when(photoStorage.resolvePhotoUrl(okKey)).thenReturn("https://presigned.example/" + okKey);

        // 1차 DB 쓰기 실패 주입 -> S3 보상 삭제(deletePhoto) 호출 및 DB 롤백 확인
        doThrow(new DataIntegrityViolationException("simulated db error"))
                .doCallRealMethod()
                .when(missionTxService)
                .completeVerification(eq(userId), eq(missionId), anyString(), anyString(), anyDouble(), any());

        mvc.perform(multipart("/api/missions/today/verify").file(pngFile()).header("Authorization", authorization))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.code").value("COMMON500"));

        verify(photoStorage, times(1)).deletePhoto(orphanKey);
        assertThat(missions.findById(missionId).orElseThrow().isVerified()).isFalse();
        assertThat(missions.findById(missionId).orElseThrow().getPhotoUrl()).isNull();
        assertThat(userColors.countByUserId(userId)).isEqualTo(0);

        // 2차 재시도 -> 정상 성공
        mvc.perform(multipart("/api/missions/today/verify").file(pngFile()).header("Authorization", authorization))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result.isVerified").value(true))
                .andExpect(jsonPath("$.result.photoUrl").value("https://presigned.example/" + okKey));
    }

    @Test
    void compensationDeleteFailureDoesNotMaskOriginal409Conflict() throws Exception {
        JsonNode today = fetchTodayMission();
        long missionId = today.path("missionId").asLong();
        String targetHex = today.path("hexCode").asText();
        String raceKey = "missions/" + userId + "/" + missionId + "_race.png";

        when(colorAnalyzer.analyze(any()))
                .thenReturn(new ColorAnalysisResult(List.of(toDominant(targetHex, 30.0)), List.of()));
        when(photoStorage.uploadMissionPhoto(eq(userId), eq(missionId), any(), eq("image/png")))
                .thenReturn(raceKey);
        // 동시 요청으로 커밋 시점에 409 충돌이 나고, 동시에 보상 S3 삭제도 503이 나더라도 원래 409 응답 유지
        doThrow(new BusinessException(ErrorCode.MISSION_ALREADY_VERIFIED))
                .when(missionTxService)
                .completeVerification(eq(userId), eq(missionId), eq(raceKey), anyString(), anyDouble(), any());
        doThrow(new BusinessException(ErrorCode.EXTERNAL_AWS_ERROR))
                .when(photoStorage).deletePhoto(raceKey);

        mvc.perform(multipart("/api/missions/today/verify").file(pngFile()).header("Authorization", authorization))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("MISSION409"));
        verify(photoStorage, times(1)).deletePhoto(raceKey);
    }
}
