package com.muldeum.backend.user;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.muldeum.backend.auth.service.KakaoClient;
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
import com.muldeum.backend.user.service.WithdrawalRetryJob;
import com.muldeum.backend.user.service.WithdrawalService;
import com.muldeum.backend.user.service.WithdrawalTxService;
import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
        "auth.jwt.secret=withdrawal-test-secret-at-least-32-bytes-long",
        "auth.kakao.app-id=1234", "auth.kakao.admin-key=test-admin-key",
        "spring.datasource.url=jdbc:h2:mem:withdrawal-test;MODE=MySQL;DATABASE_TO_LOWER=TRUE",
        "spring.jpa.hibernate.ddl-auto=create-drop", "spring.jpa.open-in-view=false",
        "app.aws.enabled=false", "app.withdrawal.retry-enabled=false"
})
@AutoConfigureMockMvc
class WithdrawalIntegrationTest {
    private static final AtomicInteger STATUS = new AtomicInteger(200);
    private static final AtomicReference<String> RESPONSE = new AtomicReference<>("{\"id\":9001}");
    private static final AtomicReference<String> FORM = new AtomicReference<>();
    private static final AtomicReference<String> HEADER = new AtomicReference<>();
    private static final HttpServer KAKAO = startKakao();

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("auth.kakao.base-url", () -> "http://127.0.0.1:" + KAKAO.getAddress().getPort());
    }

    private static HttpServer startKakao() {
        try {
            var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            server.createContext("/v1/user/unlink", exchange -> {
                FORM.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
                HEADER.set(exchange.getRequestHeaders().getFirst("Authorization"));
                byte[] bytes = RESPONSE.get().getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().set("Content-Type", "application/json");
                exchange.sendResponseHeaders(STATUS.get(), bytes.length);
                exchange.getResponseBody().write(bytes);
                exchange.close();
            });
            server.start();
            return server;
        } catch (Exception e) { throw new ExceptionInInitializerError(e); }
    }

    @AfterAll static void stopKakao() { KAKAO.stop(0); }
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @MockitoSpyBean UserRepository users;
    @Autowired DailyMissionRepository missions;
    @Autowired UserColorRepository userColors;
    @Autowired ColorRepository colors;
    @Autowired TokenService tokens;
    @Autowired org.springframework.security.crypto.password.PasswordEncoder passwords;
    @Autowired WithdrawalTxService transactions;
    @Autowired WithdrawalService withdrawal;
    @Autowired MissionTxService missionTransactions;
    @MockitoBean PhotoStorage photos;
    @MockitoSpyBean KakaoClient kakao;

    @BeforeEach void clear() {
        reset(users, photos, kakao);
        missions.deleteAll(); userColors.deleteAll(); users.deleteAll();
        STATUS.set(200); RESPONSE.set("{\"id\":9001}"); FORM.set(null); HEADER.set(null);
    }

    private User local(String id, String nickname) {
        return users.saveAndFlush(User.local(id, passwords.encode("Example1234!"), nickname));
    }
    private String auth(User user) { return "Bearer " + tokens.issue(user).accessToken(); }
    private void seedPhotos(User user) {
        var palette = colors.findAllByDefaultPaletteTrueOrderByIdAsc();
        for (int i = 0; i < 2; i++) {
            var m = DailyMission.randomMission(user, palette.get(i), LocalDate.now().minusDays(i));
            m.markVerified("missions/" + user.getId() + "/photo" + i + ".png", palette.get(i).getHexCode(), 95, LocalDateTime.now());
            missions.saveAndFlush(m);
        }
        userColors.saveAndFlush(UserColor.verified(user, palette.get(0), "missions/" + user.getId() + "/photo0.png"));
        userColors.saveAndFlush(UserColor.verified(user, palette.get(1), "missions/" + user.getId() + "/representative.png"));
    }

    @Test void localWithdrawalDeletesOnlyOwnDataAndRevokesOldToken() throws Exception {
        User user = local("withdrawuser", "탈퇴회원"); seedPhotos(user);
        User other = local("otheruser", "다른회원"); seedPhotos(other);
        long colorCount = colors.count(); String bearer = auth(user);
        doAnswer(inv -> { assertThat(TransactionSynchronizationManager.isActualTransactionActive()).isFalse(); return null; })
                .when(photos).deletePhoto(anyString());
        mvc.perform(delete("/api/users/me").header("Authorization", bearer))
                .andExpect(status().isOk()).andExpect(jsonPath("$.result.withdrawn").value(true));
        assertThat(users.existsById(user.getId())).isFalse();
        assertThat(missions.findPhotoKeysByUserId(user.getId())).isEmpty();
        assertThat(userColors.countByUserId(user.getId())).isZero();
        assertThat(users.existsById(other.getId())).isTrue();
        assertThat(userColors.countByUserId(other.getId())).isEqualTo(2);
        assertThat(colors.count()).isEqualTo(colorCount);
        verify(photos, times(3)).deletePhoto(startsWith("missions/" + user.getId() + "/"));
        verify(photos, never()).deletePhoto(startsWith("missions/" + other.getId() + "/"));
        verify(kakao, never()).unlink(anyString());
        for (String path : java.util.List.of("/api/users/me", "/api/colors", "/api/missions/today")) {
            mvc.perform(get(path).header("Authorization", bearer))
                    .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("COMMON401"));
        }
        mvc.perform(delete("/api/users/me").header("Authorization", bearer)).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"loginId\":\"withdrawuser\",\"password\":\"Example1234!\"}"))
                .andExpect(status().isUnauthorized());
        mvc.perform(post("/api/auth/signup").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"loginId\":\"withdrawuser\",\"password\":\"Example1234!\",\"nickname\":\"탈퇴회원\"}"))
                .andExpect(status().isCreated());
        mvc.perform(get("/api/users/me").header("Authorization", bearer)).andExpect(status().isUnauthorized());
    }

    @Test void kakaoWithdrawalWorksBeforeNicknameAndUsesServerAdminKey() throws Exception {
        User user = users.saveAndFlush(User.kakao("9001"));
        doAnswer(inv -> { assertThat(TransactionSynchronizationManager.isActualTransactionActive()).isFalse(); return inv.callRealMethod(); })
                .when(kakao).unlink("9001");
        mvc.perform(delete("/api/users/me").header("Authorization", auth(user)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.result.withdrawn").value(true));
        assertThat(FORM.get()).contains("target_id_type=user_id", "target_id=9001");
        assertThat(HEADER.get()).isEqualTo("KakaoAK test-admin-key");
        assertThat(users.existsById(user.getId())).isFalse();
    }

    @Test void s3FailureBlocksAccountRetainsKeysAndBackgroundRetryCompletes() throws Exception {
        User user = local("pendinguser", "재시도회원"); seedPhotos(user); String bearer = auth(user);
        doThrow(new BusinessException(ErrorCode.EXTERNAL_AWS_ERROR)).when(photos).deletePhoto(anyString());
        mvc.perform(delete("/api/users/me").header("Authorization", bearer))
                .andExpect(status().isServiceUnavailable()).andExpect(jsonPath("$.code").value("AWS503"));
        assertThat(users.findById(user.getId()).orElseThrow().isWithdrawalRequested()).isTrue();
        assertThat(userColors.countByUserId(user.getId())).isEqualTo(2);
        assertThat(missions.findPhotoKeysByUserId(user.getId())).hasSize(2);
        mvc.perform(get("/api/users/me").header("Authorization", bearer)).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/colors").header("Authorization", bearer)).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"loginId\":\"pendinguser\",\"password\":\"Example1234!\"}"))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("LOCAL401"));
        assertThatThrownBy(() -> missionTransactions.createTodayRandomMission(user.getId(), LocalDate.now().plusDays(1)))
                .isInstanceOf(BusinessException.class);
        doNothing().when(photos).deletePhoto(anyString());
        new WithdrawalRetryJob(transactions, withdrawal).retryPending();
        assertThat(users.existsById(user.getId())).isFalse();
    }

    @Test void kakaoFailureIsNotSuccessAndAlreadyUnlinkedRetryFinishes() throws Exception {
        User user = users.saveAndFlush(User.kakao("9001")); seedPhotos(user); String bearer = auth(user);
        STATUS.set(500); RESPONSE.set("{\"code\":-1}");
        mvc.perform(delete("/api/users/me").header("Authorization", bearer))
                .andExpect(status().isServiceUnavailable()).andExpect(jsonPath("$.code").value("USER503"));
        assertThat(users.findById(user.getId()).orElseThrow().isWithdrawalRequested()).isTrue();
        assertThat(userColors.countByUserId(user.getId())).isEqualTo(2);
        doReturn("9001").when(kakao).verify("valid-test-kakao-token");
        mvc.perform(post("/api/auth/kakao").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"kakaoAccessToken\":\"valid-test-kakao-token\"}"))
                .andExpect(status().isUnauthorized());
        STATUS.set(400); RESPONSE.set("{\"code\":-101}");
        mvc.perform(delete("/api/users/me").header("Authorization", bearer)).andExpect(status().isOk());
        assertThat(users.existsById(user.getId())).isFalse();
    }

    @Test void missingAdminConfigurationDoesNotStartWithdrawal() throws Exception {
        User user = users.saveAndFlush(User.kakao("9001")); seedPhotos(user);
        doThrow(new BusinessException(ErrorCode.KAKAO_UNLINK_UNAVAILABLE)).when(kakao).requireUnlinkConfigured();
        mvc.perform(delete("/api/users/me").header("Authorization", auth(user)))
                .andExpect(status().isServiceUnavailable()).andExpect(jsonPath("$.code").value("USER503"));
        assertThat(users.findById(user.getId()).orElseThrow().isWithdrawalRequested()).isFalse();
        verifyNoInteractions(photos);
        assertThat(userColors.countByUserId(user.getId())).isEqualTo(2);
    }

    @Test void dbFailureRollsBackChildDeletesAndLeavesRetryableState() throws Exception {
        User user = local("dbretryuser", "DB재시도"); seedPhotos(user); String bearer = auth(user);
        doThrow(new DataIntegrityViolationException("simulated final deletion error"))
                .when(users).delete(any(User.class));
        mvc.perform(delete("/api/users/me").header("Authorization", bearer))
                .andExpect(status().isInternalServerError()).andExpect(jsonPath("$.code").value("COMMON500"));
        assertThat(users.findById(user.getId()).orElseThrow().isWithdrawalRequested()).isTrue();
        assertThat(missions.findPhotoKeysByUserId(user.getId())).hasSize(2);
        assertThat(userColors.countByUserId(user.getId())).isEqualTo(2);
        reset(users);
        mvc.perform(delete("/api/users/me").header("Authorization", bearer)).andExpect(status().isOk());
        assertThat(users.existsById(user.getId())).isFalse();
    }

    @Test void unlinkErrorsOtherThanExplicitNotLinkedAreRejected() {
        STATUS.set(400); RESPONSE.set("{\"code\":-401}");
        assertThatThrownBy(() -> kakao.unlink("9001")).isInstanceOf(BusinessException.class);
        STATUS.set(200); RESPONSE.set("{\"id\":9999}");
        assertThatThrownBy(() -> kakao.unlink("9001")).isInstanceOf(BusinessException.class);
        KakaoClient missingKey = new KakaoClient("http://127.0.0.1:" + KAKAO.getAddress().getPort(), 1234, "");
        assertThatThrownBy(missingKey::requireUnlinkConfigured).isInstanceOf(BusinessException.class);
    }

    @Test void swaggerAndUnauthorizedDeletionAreDocumented() throws Exception {
        mvc.perform(delete("/api/users/me")).andExpect(status().isUnauthorized());
        mvc.perform(get("/health")).andExpect(status().isOk());
        mvc.perform(get("/swagger-ui/index.html")).andExpect(status().isOk());
        mvc.perform(get("/v3/api-docs")).andExpect(status().isOk())
                .andExpect(jsonPath("$.servers[0].url").value("/"))
                .andExpect(jsonPath("$.paths['/api/users/me'].delete.responses['200']").exists())
                .andExpect(jsonPath("$.paths['/api/users/me'].delete.responses['503']").exists());
    }
}
