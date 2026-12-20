package com.muldeum.backend.mission.service;

import com.muldeum.backend.color.entity.Color;
import com.muldeum.backend.mission.domain.ColorSimilarityMatcher;
import com.muldeum.backend.mission.dto.MissionVerifyResponse;
import com.muldeum.backend.mission.entity.DailyMission;
import com.muldeum.backend.mission.infra.ColorAnalysisResult;
import com.muldeum.backend.mission.infra.ColorAnalyzer;
import com.muldeum.backend.mission.infra.DominantColor;
import com.muldeum.backend.mission.infra.LocalImageColorAnalyzer;
import com.muldeum.backend.mission.infra.PhotoStorage;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.mock.web.MockMultipartFile;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class MissionServiceColorFallbackTest {

    private static final Long USER_ID = 1L;
    private static final Long MISSION_ID = 10L;
    private static final String AWS_COLLIDED_HEX = "#D8BFD8";

    private MissionTxService missionTxService;
    private ColorAnalyzer awsAnalyzer;
    private LocalImageColorAnalyzer localFallbackAnalyzer;
    private PhotoStorage photoStorage;
    private MissionService missionService;

    @BeforeEach
    void setUp() {
        missionTxService = mock(MissionTxService.class);
        awsAnalyzer = mock(ColorAnalyzer.class);
        localFallbackAnalyzer = spy(new LocalImageColorAnalyzer(10));
        photoStorage = mock(PhotoStorage.class);
        Clock fixedClock = Clock.fixed(Instant.parse("2026-12-20T09:00:00Z"), ZoneOffset.UTC);

        missionService = new MissionService(
                missionTxService,
                awsAnalyzer,
                localFallbackAnalyzer,
                new ColorSimilarityMatcher(2.0),
                photoStorage,
                fixedClock);

        when(photoStorage.uploadMissionPhoto(anyLong(), anyLong(), any(), anyString()))
                .thenReturn("missions/1/10_test.png");
        when(photoStorage.resolvePhotoUrl(anyString()))
                .thenReturn("https://example.com/missions/1/10_test.png");
        when(missionTxService.completeVerification(anyLong(), anyLong(), anyString(), anyString(), anyDouble(), any()))
                .thenReturn(100L);
    }

    @Test
    void passesBlueImageWhenAwsReturnsCollidedD8BFD8ByFallingBackToLocalPixels() throws Exception {
        stubTodayMission("파랑", "#A9B9FF");
        when(awsAnalyzer.analyze(any())).thenReturn(awsD8BFD8Result());

        MissionVerifyResponse response = missionService.verifyTodayPhoto(USER_ID, solidPng("#A9B9FF"));

        assertThat(response.isVerified()).isTrue();
        assertThat(response.representativeColors()).contains("#A9B9FF");
        verify(localFallbackAnalyzer).analyze(any());
        verify(photoStorage).uploadMissionPhoto(anyLong(), anyLong(), any(), anyString());
    }

    @Test
    void passesPurpleImageWhenAwsReturnsCollidedD8BFD8ByFallingBackToLocalPixels() throws Exception {
        stubTodayMission("보라", "#DCC2FA");
        when(awsAnalyzer.analyze(any())).thenReturn(awsD8BFD8Result());

        MissionVerifyResponse response = missionService.verifyTodayPhoto(USER_ID, solidPng("#DCC2FA"));

        assertThat(response.isVerified()).isTrue();
        assertThat(response.representativeColors()).contains("#DCC2FA");
        verify(localFallbackAnalyzer).analyze(any());
        verify(photoStorage).uploadMissionPhoto(anyLong(), anyLong(), any(), anyString());
    }

    @ParameterizedTest(name = "목표={0}({1}) / 촬영이미지={2} -> 오탐 없이 실패")
    @CsvSource({
            "보라,#DCC2FA,#A9B9FF",
            "파랑,#A9B9FF,#DCC2FA",
            "파랑,#A9B9FF,#D32F2F",
            "보라,#DCC2FA,#D32F2F",
            "파랑,#A9B9FF,#4CAF50",
            "보라,#DCC2FA,#4CAF50",
            "파랑,#A9B9FF,#FFE680",
            "보라,#DCC2FA,#FFE680"
    })
    void rejectsWrongColorEvenWhenAwsReturnsD8BFD8AndLocalFallbackRuns(
            String targetName,
            String targetHex,
            String actualImageHex) throws Exception {
        stubTodayMission(targetName, targetHex);
        when(awsAnalyzer.analyze(any())).thenReturn(awsD8BFD8Result());

        MissionVerifyResponse response = missionService.verifyTodayPhoto(USER_ID, solidPng(actualImageHex));

        assertThat(response.isVerified()).isFalse();
        assertThat(response.matchedIndex()).isNull();
        assertThat(response.photoUrl()).isNull();
        verify(localFallbackAnalyzer).analyze(any());
        verify(photoStorage, never()).uploadMissionPhoto(anyLong(), anyLong(), any(), anyString());
    }

    @Test
    void skipsLocalFallbackWhenAwsAlreadyPasses() throws Exception {
        stubTodayMission("파랑", "#A9B9FF");
        when(awsAnalyzer.analyze(any())).thenReturn(new ColorAnalysisResult(
                List.of(new DominantColor("#4169E1", 0x41, 0x69, 0xE1, 60.0)),
                List.of()));

        MissionVerifyResponse response = missionService.verifyTodayPhoto(USER_ID, solidPng("#4169E1"));

        assertThat(response.isVerified()).isTrue();
        verify(localFallbackAnalyzer, never()).analyze(any());
    }

    @Test
    void skipsDuplicateFallbackWhenPrimaryAnalyzerIsAlreadyLocal() throws Exception {
        LocalImageColorAnalyzer primaryLocal = spy(new LocalImageColorAnalyzer(10));
        MissionService localOnlyService = new MissionService(
                missionTxService,
                primaryLocal,
                localFallbackAnalyzer,
                new ColorSimilarityMatcher(2.0),
                photoStorage,
                Clock.fixed(Instant.parse("2026-12-20T09:00:00Z"), ZoneOffset.UTC));
        stubTodayMission("파랑", "#A9B9FF");

        MissionVerifyResponse response = localOnlyService.verifyTodayPhoto(USER_ID, solidPng("#D32F2F"));

        assertThat(response.isVerified()).isFalse();
        verify(primaryLocal).analyze(any());
        verify(localFallbackAnalyzer, never()).analyze(any());
    }

    private void stubTodayMission(String colorName, String hexCode) {
        Color targetColor = new Color(hexCode, colorName, true);
        DailyMission mission = mock(DailyMission.class);
        when(mission.getId()).thenReturn(MISSION_ID);
        when(mission.isVerified()).thenReturn(false);
        when(mission.getColor()).thenReturn(targetColor);
        when(missionTxService.findMissionWithColor(anyLong(), any())).thenReturn(Optional.of(mission));
    }

    private ColorAnalysisResult awsD8BFD8Result() {
        return new ColorAnalysisResult(
                List.of(new DominantColor(AWS_COLLIDED_HEX, 0xD8, 0xBF, 0xD8, 100.0)),
                List.of());
    }

    private MockMultipartFile solidPng(String hexCode) throws Exception {
        int rgb = Integer.parseInt(hexCode.substring(1), 16);
        BufferedImage image = new BufferedImage(32, 32, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = image.createGraphics();
        g.setColor(new java.awt.Color(rgb));
        g.fillRect(0, 0, 32, 32);
        g.dispose();

        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(image, "png", out);
        return new MockMultipartFile("image", "test.png", "image/png", out.toByteArray());
    }
}
