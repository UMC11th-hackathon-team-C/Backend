package com.muldeum.backend.mission;

import com.muldeum.backend.auth.service.TokenService;
import com.muldeum.backend.color.entity.UserColor;
import com.muldeum.backend.color.repository.ColorRepository;
import com.muldeum.backend.color.repository.UserColorRepository;
import com.muldeum.backend.global.exception.BusinessException;
import com.muldeum.backend.global.exception.ErrorCode;
import com.muldeum.backend.mission.entity.DailyMission;
import com.muldeum.backend.mission.infra.PhotoStorage;
import com.muldeum.backend.mission.repository.DailyMissionRepository;
import com.muldeum.backend.mission.service.MissionTxService;
import com.muldeum.backend.user.entity.User;
import com.muldeum.backend.user.repository.UserRepository;
import java.time.LocalDate;
import java.time.LocalDateTime;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.boot.test.mock.mockito.SpyBean;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
        "auth.jwt.secret=photo-delete-test-secret-at-least-32-bytes-long",
        "spring.datasource.url=jdbc:h2:mem:photo-delete-test;MODE=MySQL;DATABASE_TO_LOWER=TRUE",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "app.aws.enabled=false",
        "spring.jpa.open-in-view=false"
})
@AutoConfigureMockMvc
class PhotoDeletionIntegrationTest {
    @Autowired MockMvc mvc;
    @Autowired UserRepository users;
    @Autowired ColorRepository colors;
    @Autowired UserColorRepository userColors;
    @Autowired DailyMissionRepository missions;
    @Autowired TokenService tokens;
    @MockBean PhotoStorage storage;
    @SpyBean MissionTxService transactions;

    private static final String OLD_KEY = "missions/delete-test/old.png";
    private static final String KEY = "missions/delete-test/current.png";
    private Long userId;
    private Long missionId;
    private Long userColorId;
    private String authorization;

    @BeforeEach
    void setup() {
        missions.deleteAll();
        userColors.deleteAll();
        users.deleteAll();
        User user = User.kakao("delete-test");
        user.setInitialNickname("삭제검증");
        user = users.saveAndFlush(user);
        userId = user.getId();
        authorization = "Bearer " + tokens.issue(user).accessToken();
        var color = colors.findAllByDefaultPaletteTrueOrderByIdAsc().get(0);
        LocalDate today = LocalDate.of(2026, 12, 19);
        DailyMission old = DailyMission.randomMission(user, color, today.minusDays(1));
        old.markVerified(OLD_KEY, color.getHexCode(), 90.0, LocalDateTime.of(2026, 12, 18, 12, 0));
        missions.saveAndFlush(old);
        DailyMission current = DailyMission.randomMission(user, color, today);
        current.markVerified(KEY, color.getHexCode(), 90.0, LocalDateTime.of(2026, 12, 19, 12, 0));
        missionId = missions.saveAndFlush(current).getId();
        UserColor owned = UserColor.verified(user, color, OLD_KEY);
        owned.recordVerification(KEY);
        userColorId = userColors.saveAndFlush(owned).getId();
    }

    private String path() {
        return "/api/collections/" + missionId + "/photo";
    }

    private void assertMetadataIntact() {
        assertThat(missions.findById(missionId).orElseThrow().getPhotoUrl()).isEqualTo(KEY);
        assertThat(userColors.findById(userColorId).orElseThrow().getRepresentativePhotoUrl()).isEqualTo(KEY);
    }

    private void assertDeletedButCollectionPreserved() {
        DailyMission mission = missions.findById(missionId).orElseThrow();
        assertThat(mission.getPhotoUrl()).isNull();
        assertThat(mission.isVerified()).isTrue();
        UserColor owned = userColors.findById(userColorId).orElseThrow();
        assertThat(owned.getRepresentativePhotoUrl()).isEqualTo(OLD_KEY);
        assertThat(owned.getVerifyCount()).isEqualTo(2);
        assertThat(userColors.countByUserId(userId)).isEqualTo(1);
        assertThat(missions.countByUserIdAndVerifiedTrue(userId)).isEqualTo(2);
    }

    @Test
    void s3FailureKeepsMetadataAndSameRequestCanRetry() throws Exception {
        doAnswer(invocation -> {
            assertThat(TransactionSynchronizationManager.isActualTransactionActive()).isFalse();
            assertMetadataIntact();
            throw new BusinessException(ErrorCode.EXTERNAL_AWS_ERROR);
        }).doAnswer(invocation -> {
            assertThat(TransactionSynchronizationManager.isActualTransactionActive()).isFalse();
            assertMetadataIntact();
            return null;
        }).when(storage).deletePhoto(KEY);

        mvc.perform(delete(path()).header("Authorization", authorization))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.code").value("AWS503"))
                .andExpect(jsonPath("$.result").isEmpty());
        assertMetadataIntact();

        mvc.perform(delete(path()).header("Authorization", authorization))
                .andExpect(status().isOk()).andExpect(jsonPath("$.result.deleted").value(true));
        assertDeletedButCollectionPreserved();
        verify(storage, times(2)).deletePhoto(KEY);
        mvc.perform(delete(path()).header("Authorization", authorization))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("COLLECTION404"));
        verify(storage, times(2)).deletePhoto(KEY);
    }

    @Test
    void dbWriteFailureAfterS3DeleteAlsoAllowsRetry() throws Exception {
        doThrow(new DataIntegrityViolationException("simulated database write failure"))
                .doCallRealMethod().when(transactions).clearPhotoAndReplaceRepresentative(userId, missionId);

        mvc.perform(delete(path()).header("Authorization", authorization))
                .andExpect(status().isInternalServerError()).andExpect(jsonPath("$.code").value("COMMON500"));
        assertMetadataIntact();
        verify(storage).deletePhoto(KEY);
        mvc.perform(delete(path()).header("Authorization", authorization))
                .andExpect(status().isOk()).andExpect(jsonPath("$.result.deleted").value(true));
        assertDeletedButCollectionPreserved();
        verify(storage, times(2)).deletePhoto(KEY);
    }

    @Test
    void anotherUserCannotDeletePhotoAndSwaggerDocuments503() throws Exception {
        User other = User.kakao("other-delete-test");
        other.setInitialNickname("다른회원");
        String otherToken = tokens.issue(users.saveAndFlush(other)).accessToken();
        mvc.perform(delete(path()).header("Authorization", "Bearer " + otherToken))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("COMMON404"));
        verifyNoInteractions(storage);
        assertMetadataIntact();
        mvc.perform(get("/v3/api-docs")).andExpect(status().isOk())
                .andExpect(jsonPath("$.paths['/api/collections/{missionId}/photo'].delete.responses['503']").exists());
    }
}
