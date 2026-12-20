package com.muldeum.backend.mission;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.muldeum.backend.auth.service.TokenService;
import com.muldeum.backend.color.entity.Color;
import com.muldeum.backend.color.entity.UserColor;
import com.muldeum.backend.color.repository.ColorRepository;
import com.muldeum.backend.color.repository.UserColorRepository;
import com.muldeum.backend.mission.repository.DailyMissionRepository;
import com.muldeum.backend.user.entity.User;
import com.muldeum.backend.user.repository.UserRepository;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
        "auth.jwt.secret=mock-api-test-secret-at-least-32-bytes-long",
        "spring.datasource.url=jdbc:h2:mem:real-mission-api-test;MODE=MySQL;DATABASE_TO_LOWER=TRUE",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "app.aws.enabled=false"
})
@AutoConfigureMockMvc
class MockMissionApiIntegrationTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper mapper;
    @Autowired UserRepository users;
    @Autowired ColorRepository colors;
    @Autowired UserColorRepository userColors;
    @Autowired DailyMissionRepository dailyMissions;
    @Autowired TokenService tokens;
    @Autowired Clock clock;

    private User testUser;
    private String authorization;

    @BeforeEach
    void setup() {
        setDate(LocalDate.of(2026, 12, 20));
        dailyMissions.deleteAll();
        userColors.deleteAll();
        users.deleteAll();

        User user = User.kakao("real-api-test-user");
        user.setInitialNickname("검증회원");
        testUser = users.saveAndFlush(user);
        authorization = "Bearer " + tokens.issue(testUser).accessToken();
    }

    @org.springframework.boot.test.context.TestConfiguration
    static class TimeTestConfig {
        @org.springframework.context.annotation.Bean
        @org.springframework.context.annotation.Primary
        Clock testClock() { return new AdjustableClock(); }
    }

    static class AdjustableClock extends Clock {
        private java.time.Instant current = java.time.Instant.parse("2026-12-20T03:00:00Z");
        @Override public java.time.ZoneId getZone() { return java.time.ZoneId.of("Asia/Seoul"); }
        @Override public Clock withZone(java.time.ZoneId zone) { return Clock.fixed(current, zone); }
        @Override public java.time.Instant instant() { return current; }
    }

    private void setDate(LocalDate date) {
        ((AdjustableClock) clock).current = date.atTime(12, 0)
                .atZone(java.time.ZoneId.of("Asia/Seoul")).toInstant();
    }

    // 과거 날짜 기준으로 누적 사진 인증 일수와 도감 보유 색상을 함께 세팅
    private void seedVerifiedDays(int days, List<Color> palette, int distinctColorCount) {
        LocalDate baseDate = LocalDate.now(clock);
        for (int i = 0; i < days; i++) {
            LocalDate missionDate = baseDate.minusDays(days - i);
            Color color = palette.get(i % distinctColorCount);
            String photoKey = "missions/1/" + i + ".jpg";
            var mission = com.muldeum.backend.mission.entity.DailyMission.randomMission(testUser, color, missionDate);
            mission.markVerified(photoKey, color.getHexCode(), 95.0, missionDate.atTime(12, 0));
            dailyMissions.save(mission);

            userColors.findByUserIdAndColorId(testUser.getId(), color.getId())
                    .ifPresentOrElse(
                            existing -> existing.recordVerification(photoKey),
                            () -> userColors.save(UserColor.verified(testUser, color, photoKey)));
        }
        dailyMissions.flush();
        userColors.flush();
    }

    private byte[] solidColorImage(String format, String hexCode) throws Exception {
        int rgb = Integer.parseInt(hexCode.substring(1), 16);
        BufferedImage img = new BufferedImage(16, 16, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        g.setColor(new java.awt.Color(rgb));
        g.fillRect(0, 0, 16, 16);
        g.dispose();
        var bytes = new ByteArrayOutputStream();
        ImageIO.write(img, format, bytes);
        return bytes.toByteArray();
    }

    @Test
    void seedsTwelveDefaultColorsAndVerifiesFullMissionAndCollectionFlow() throws Exception {
        assertThat(colors.findAllByDefaultPaletteTrueOrderByIdAsc()).hasSize(12);

        // 1) 오늘의 색 조회
        String todayJson = mvc.perform(get("/api/missions/today").header("Authorization", authorization))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("COMMON200"))
                .andExpect(jsonPath("$.result.isVerified").value(false))
                .andReturn().getResponse().getContentAsString();
        JsonNode todayResult = mapper.readTree(todayJson).path("result");
        long missionId = todayResult.path("missionId").asLong();
        String targetHex = todayResult.path("hexCode").asText();

        // 2) 불일치 색 업로드 -> 실패(isVerified=false, photoUrl=null)
        String wrongHex = "#FFA8A0".equalsIgnoreCase(targetHex) ? "#1E3A8A" : "#D32F2F";
        var failFile = new MockMultipartFile("image", "wrong.png", "image/png", solidColorImage("png", wrongHex));
        mvc.perform(multipart("/api/missions/today/verify").file(failFile).header("Authorization", authorization))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result.isVerified").value(false))
                .andExpect(jsonPath("$.result.photoUrl").isEmpty());

        // 3) 일치 색 업로드 -> 성공(isVerified=true, 도감 등록, 프로필 카운트 증가)
        var okFile = new MockMultipartFile("image", "ok.png", "image/png", solidColorImage("png", targetHex));
        mvc.perform(multipart("/api/missions/today/verify").file(okFile).header("Authorization", authorization))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result.isVerified").value(true))
                .andExpect(jsonPath("$.result.matchedIndex").value(1))
                .andExpect(jsonPath("$.result.photoUrl").isNotEmpty())
                .andExpect(jsonPath("$.result.userColorId").isNumber());

        mvc.perform(get("/api/users/me").header("Authorization", authorization))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result.verifiedDayCount").value(1))
                .andExpect(jsonPath("$.result.colorCount").value(1));

        // 4) 당일 재인증 시도 -> 409 MISSION409 차단
        mvc.perform(multipart("/api/missions/today/verify").file(okFile).header("Authorization", authorization))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("MISSION409"));

        // 5) 월간 컬렉션 조회 -> 사진 삭제 -> 상세 재조회(200 OK, photoUrl=null) -> 재인증 여전히 409
        LocalDate today = LocalDate.now(clock);
        mvc.perform(get("/api/collections/monthly")
                        .param("year", String.valueOf(today.getYear()))
                        .param("month", String.valueOf(today.getMonthValue()))
                        .header("Authorization", authorization))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result.days[0].missionId").value(missionId))
                .andExpect(jsonPath("$.result.days[0].hasPhoto").value(true))
                .andExpect(jsonPath("$.result.days[0].isVerified").value(true));

        mvc.perform(delete("/api/collections/" + missionId + "/photo").header("Authorization", authorization))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result.deleted").value(true));

        mvc.perform(get("/api/collections/" + missionId).header("Authorization", authorization))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result.hasPhoto").value(false))
                .andExpect(jsonPath("$.result.photoUrl").isEmpty());

        mvc.perform(delete("/api/collections/" + missionId + "/photo").header("Authorization", authorization))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("COLLECTION404"));

        mvc.perform(multipart("/api/missions/today/verify").file(okFile).header("Authorization", authorization))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("MISSION409"));
    }

    @Test
    void colorMixConsumesChanceAndReservesTomorrowOnlyWhenSaved() throws Exception {
        List<Color> palette = colors.findAllByDefaultPaletteTrueOrderByIdAsc();
        // 7일 인증 세팅 (조합 기회 1회 부여)
        seedVerifiedDays(7, palette, 7);
        Color red = palette.stream().filter(c -> c.getName().equals("빨강")).findFirst().orElseThrow();
        Color blue = palette.stream().filter(c -> c.getName().equals("파랑")).findFirst().orElseThrow();

        // 미리보기: 빨강 + 파랑 = 보라 (기회 차감 없음)
        mvc.perform(get("/api/colors/mix/preview")
                        .param("firstColorId", String.valueOf(red.getId()))
                        .param("secondColorId", String.valueOf(blue.getId()))
                        .header("Authorization", authorization))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result.name").value("보라"));

        mvc.perform(get("/api/colors").header("Authorization", authorization))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result.collectedCount").value(7))
                .andExpect(jsonPath("$.result.availableMixCount").value(1))
                .andExpect(jsonPath("$.result.canMixToday").value(true))
                .andExpect(jsonPath("$.result.colors[0].canUseForMix").value(true));

        // 저장하지 않기(saveToCollection=false) -> 기회만 차감되고 내일 예약·도감 등록 없음
        mvc.perform(post("/api/colors/mix").header("Authorization", authorization)
                        .contentType("application/json")
                        .content("{\"firstColorId\":" + red.getId()
                                + ",\"secondColorId\":" + blue.getId()
                                + ",\"saveToCollection\":false}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result.newColor.name").value("보라"))
                .andExpect(jsonPath("$.result.userColorId").isEmpty())
                .andExpect(jsonPath("$.result.reservedDate").isEmpty())
                .andExpect(jsonPath("$.result.availableMixCount").value(0))
                .andExpect(jsonPath("$.result.canMixToday").value(false));

        // 같은 날 2회차 조합 시도 -> 기회 부족(COLOR401)
        mvc.perform(post("/api/colors/mix").header("Authorization", authorization)
                        .contentType("application/json")
                        .content("{\"firstColorId\":" + red.getId() + ",\"secondColorId\":" + blue.getId() + "}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COLOR401"));
    }

    @Test
    void colorMixWithSaveOnlyReservesTomorrow() throws Exception {
        List<Color> palette = colors.findAllByDefaultPaletteTrueOrderByIdAsc();
        seedVerifiedDays(7, palette, 7);
        Color red = palette.stream().filter(c -> c.getName().equals("빨강")).findFirst().orElseThrow();
        Color blue = palette.stream().filter(c -> c.getName().equals("파랑")).findFirst().orElseThrow();

        // saveToCollection 생략 시 기본 true -> 내일 미션만 예약
        mvc.perform(post("/api/colors/mix").header("Authorization", authorization)
                        .contentType("application/json")
                        .content("{\"firstColorId\":" + red.getId() + ",\"secondColorId\":" + blue.getId() + "}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result.newColor.name").value("보라"))
                .andExpect(jsonPath("$.result.userColorId").isEmpty())
                .andExpect(jsonPath("$.result.reservedDate").value(LocalDate.now(clock).plusDays(1).toString()));

        mvc.perform(get("/api/missions/today").header("Authorization", authorization))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result.tomorrowColor.name").value("보라"));
    }

    @Test
    void mixedColorRequiresNextDayPhotoAndKeepsRecipeAfterVerification() throws Exception {
        List<Color> palette = colors.findAllByDefaultPaletteTrueOrderByIdAsc();
        seedVerifiedDays(7, palette, 7);
        Color red = palette.get(0), blue = palette.get(6), purple = palette.get(8);
        mvc.perform(post("/api/colors/mix").header("Authorization", authorization)
                        .contentType("application/json")
                        .content("{\"firstColorId\":" + red.getId() + ",\"secondColorId\":" + blue.getId()
                                + ",\"saveToCollection\":true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result.userColorId").isEmpty())
                .andExpect(jsonPath("$.result.reservedDate").value("2026-12-21"));
        assertThat(userColors.findByUserIdAndColorId(testUser.getId(), purple.getId())).isEmpty();
        mvc.perform(get("/api/colors").header("Authorization", authorization))
                .andExpect(jsonPath("$.result.collectedCount").value(7))
                .andExpect(jsonPath("$.result.availableMixCount").value(0));

        setDate(LocalDate.of(2026, 12, 21));
        mvc.perform(get("/api/missions/today").header("Authorization", authorization))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result.sourceType").value("MIXED"))
                .andExpect(jsonPath("$.result.hexCode").value(purple.getHexCode()));
        var wrong = new MockMultipartFile("image", "wrong.png", "image/png", solidColorImage("png", "#00FF00"));
        mvc.perform(multipart("/api/missions/today/verify").file(wrong).header("Authorization", authorization))
                .andExpect(status().isOk()).andExpect(jsonPath("$.result.isVerified").value(false));
        assertThat(userColors.countByUserId(testUser.getId())).isEqualTo(7);
        var photo = new MockMultipartFile("image", "purple.png", "image/png", solidColorImage("png", purple.getHexCode()));
        String json = mvc.perform(multipart("/api/missions/today/verify").file(photo).header("Authorization", authorization))
                .andExpect(status().isOk()).andExpect(jsonPath("$.result.isVerified").value(true))
                .andReturn().getResponse().getContentAsString();
        long userColorId = mapper.readTree(json).path("result").path("userColorId").asLong();
        mvc.perform(get("/api/colors/" + userColorId).header("Authorization", authorization))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result.acquireType").value("MIXED"))
                .andExpect(jsonPath("$.result.verifyCount").value(1))
                .andExpect(jsonPath("$.result.acquiredDate").value("2026-12-21"))
                .andExpect(jsonPath("$.result.parentColor1.colorId").value(red.getId()))
                .andExpect(jsonPath("$.result.parentColor2.colorId").value(blue.getId()));
        mvc.perform(get("/api/users/me").header("Authorization", authorization))
                .andExpect(jsonPath("$.result.colorCount").value(8));
        // 조합 예약 미션의 사진 인증도 7일 누적 카운트에 포함 (8일차 -> 1/7)
        mvc.perform(get("/api/colors").header("Authorization", authorization))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result.collectedCount").value(8))
                .andExpect(jsonPath("$.result.progressCount").value(1))
                .andExpect(jsonPath("$.result.remainingToNextMix").value(6))
                .andExpect(jsonPath("$.result.availableMixCount").value(0));
        mvc.perform(multipart("/api/missions/today/verify").file(photo).header("Authorization", authorization))
                .andExpect(status().isConflict());
        assertThat(userColors.countByUserId(testUser.getId())).isEqualTo(8);

        long missionId = dailyMissions.findByUserIdAndMissionDateWithColor(
                testUser.getId(), LocalDate.now(clock)).orElseThrow().getId();
        mvc.perform(delete("/api/collections/" + missionId + "/photo").header("Authorization", authorization))
                .andExpect(status().isOk());
        assertThat(userColors.countByUserId(testUser.getId())).isEqualTo(8);
    }

    @Test
    void legacyUnverifiedMixedColorIsHiddenUntilPhotoVerification() throws Exception {
        List<Color> palette = colors.findAllByDefaultPaletteTrueOrderByIdAsc();
        Color red = palette.get(0), blue = palette.get(6), purple = palette.get(8);
        UserColor legacy = userColors.saveAndFlush(UserColor.mixed(testUser, purple, red, blue));
        mvc.perform(get("/api/colors").header("Authorization", authorization))
                .andExpect(status().isOk()).andExpect(jsonPath("$.result.collectedCount").value(0));
        mvc.perform(get("/api/users/me").header("Authorization", authorization))
                .andExpect(jsonPath("$.result.colorCount").value(0));
        mvc.perform(get("/api/colors/" + legacy.getId()).header("Authorization", authorization))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/colors/mix/preview").param("firstColorId", purple.getId().toString())
                        .param("secondColorId", red.getId().toString()).header("Authorization", authorization))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("COLOR400"));
        setDate(LocalDate.of(2026, 12, 21));
        // 기존 버전에서 생성되어 재료 정보가 없는 예약도 인증할 수 있습니다.
        dailyMissions.saveAndFlush(com.muldeum.backend.mission.entity.DailyMission.mixedMission(
                testUser, purple, LocalDate.now(clock)));
        var photo = new MockMultipartFile("image", "purple.png", "image/png", solidColorImage("png", purple.getHexCode()));
        mvc.perform(multipart("/api/missions/today/verify").file(photo).header("Authorization", authorization))
                .andExpect(status().isOk()).andExpect(jsonPath("$.result.userColorId").value(legacy.getId()));
        mvc.perform(get("/api/colors/" + legacy.getId()).header("Authorization", authorization))
                .andExpect(status().isOk()).andExpect(jsonPath("$.result.verifyCount").value(1))
                .andExpect(jsonPath("$.result.acquiredDate").value("2026-12-21"));
        assertThat(userColors.count()).isEqualTo(1);
    }

    @Test
    void verifyingAlreadyOwnedMixedResultDoesNotDuplicateOrChangeOriginalAcquireType() throws Exception {
        List<Color> palette = colors.findAllByDefaultPaletteTrueOrderByIdAsc();
        Color red = palette.get(0), yellow = palette.get(2), orange = palette.get(1);
        seedVerifiedDays(7, palette, 7);
        mvc.perform(post("/api/colors/mix").header("Authorization", authorization).contentType("application/json")
                        .content("{\"firstColorId\":" + red.getId() + ",\"secondColorId\":" + yellow.getId() + "}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.result.userColorId").isEmpty());
        setDate(LocalDate.of(2026, 12, 21));
        var photo = new MockMultipartFile("image", "orange.png", "image/png", solidColorImage("png", orange.getHexCode()));
        mvc.perform(multipart("/api/missions/today/verify").file(photo).header("Authorization", authorization))
                .andExpect(status().isOk()).andExpect(jsonPath("$.result.isVerified").value(true));
        UserColor owned = userColors.findByUserIdAndColorId(testUser.getId(), orange.getId()).orElseThrow();
        assertThat(owned.getVerifyCount()).isEqualTo(2);
        assertThat(owned.getAcquireType().name()).isEqualTo("VERIFIED");
        assertThat(userColors.countByUserId(testUser.getId())).isEqualTo(7);
    }

    @Test
    void mixChancesStackEverySevenVerifiedDaysAndLimitOncePerDay() throws Exception {
        List<Color> palette = colors.findAllByDefaultPaletteTrueOrderByIdAsc();
        seedVerifiedDays(14, palette, 7);
        Color red = palette.get(0), blue = palette.get(6);

        // 14일 인증 누적 -> 조합권 2개 보유, 오늘 사용 가능
        mvc.perform(get("/api/colors").header("Authorization", authorization))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result.collectedCount").value(7))
                .andExpect(jsonPath("$.result.progressCount").value(0))
                .andExpect(jsonPath("$.result.remainingToNextMix").value(7))
                .andExpect(jsonPath("$.result.availableMixCount").value(2))
                .andExpect(jsonPath("$.result.canMixToday").value(true));

        // 오늘 1회 사용 -> 조합권 1개 남지만 하루 1회 제한으로 당일 재사용 불가
        mvc.perform(post("/api/colors/mix").header("Authorization", authorization)
                        .contentType("application/json")
                        .content("{\"firstColorId\":" + red.getId() + ",\"secondColorId\":" + blue.getId() + "}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result.availableMixCount").value(1))
                .andExpect(jsonPath("$.result.canMixToday").value(false));

        mvc.perform(post("/api/colors/mix").header("Authorization", authorization)
                        .contentType("application/json")
                        .content("{\"firstColorId\":" + red.getId() + ",\"secondColorId\":" + blue.getId() + "}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("COLOR409"));

        // 다음 날 -> 쌓아둔 조합권 1개 사용 가능
        setDate(LocalDate.of(2026, 12, 21));
        mvc.perform(get("/api/colors").header("Authorization", authorization))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result.availableMixCount").value(1))
                .andExpect(jsonPath("$.result.canMixToday").value(true));

        mvc.perform(post("/api/colors/mix").header("Authorization", authorization)
                        .contentType("application/json")
                        .content("{\"firstColorId\":" + red.getId() + ",\"secondColorId\":" + blue.getId() + "}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result.availableMixCount").value(0))
                .andExpect(jsonPath("$.result.canMixToday").value(false));
    }

    @Test
    void cannotMixTodayWhenOnlyOneVerifiedColorEvenWithSevenVerifiedDays() throws Exception {
        List<Color> palette = colors.findAllByDefaultPaletteTrueOrderByIdAsc();
        seedVerifiedDays(7, palette, 1);

        mvc.perform(get("/api/colors").header("Authorization", authorization))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result.collectedCount").value(1))
                .andExpect(jsonPath("$.result.availableMixCount").value(1))
                .andExpect(jsonPath("$.result.canMixToday").value(false));
    }

    @Test
    void missingAndMalformedParametersReturn400() throws Exception {
        for (String path : List.of("/api/collections/monthly?month=12",
                "/api/collections/monthly?year=2026", "/api/collections/monthly?year=abc&month=12",
                "/api/collections/monthly?year=2026&month=abc", "/api/collections/abc", "/api/colors/abc")) {
            mvc.perform(get(path).header("Authorization", authorization))
                    .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("COMMON400"));
        }
        mvc.perform(multipart("/api/missions/today/verify")
                        .file(new MockMultipartFile("other", "photo.png", "image/png", solidColorImage("png", "#FFA8A0")))
                        .header("Authorization", authorization))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("COMMON400"));
    }

    @Test
    void invalidCalendarRangesReturn400() throws Exception {
        for (String query : List.of("year=0&month=12", "year=-1&month=12", "year=10000&month=12",
                "year=1000000000&month=12", "year=2026&month=0", "year=2026&month=13")) {
            mvc.perform(get("/api/collections/monthly?" + query).header("Authorization", authorization))
                    .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("COMMON400"));
        }
        for (int year : List.of(1, 9999)) {
            mvc.perform(get("/api/collections/monthly").param("year", String.valueOf(year)).param("month", "12")
                            .header("Authorization", authorization)).andExpect(status().isOk());
        }
    }

    @Test
    void rejectsEmptyTextSpoofedAndBrokenImages() throws Exception {
        for (var file : List.of(new MockMultipartFile("image", "empty.png", "image/png", new byte[0]),
                new MockMultipartFile("image", "bad.txt", "text/plain", "not an image".getBytes()),
                new MockMultipartFile("image", "fake.png", "image/png", "not an image".getBytes()),
                new MockMultipartFile("image", "wrong.jpg", "image/jpeg", solidColorImage("png", "#FFA8A0")),
                new MockMultipartFile("image", "broken.png", "image/png", new byte[]{(byte) 137, 80, 78, 71}))) {
            mvc.perform(multipart("/api/missions/today/verify").file(file).header("Authorization", authorization))
                    .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("COMMON400"));
        }
    }

    @Test
    void rejectsOversizedImageWith413() throws Exception {
        var file = new MockMultipartFile("image", "large.png", "image/png", new byte[5 * 1024 * 1024 + 1]);
        mvc.perform(multipart("/api/missions/today/verify").file(file).header("Authorization", authorization))
                .andExpect(status().isPayloadTooLarge()).andExpect(jsonPath("$.code").value("COMMON413"));
    }

    @Test
    void invalidMixRequestReturns400() throws Exception {
        for (String json : List.of("{", "{}", "{\"firstColorId\":1,\"secondColorId\":1}")) {
            mvc.perform(post("/api/colors/mix").contentType("application/json").content(json)
                            .header("Authorization", authorization))
                    .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("COMMON400"));
        }
    }

    @Test
    void securityAndSwaggerRemainCompatible() throws Exception {
        mvc.perform(get("/api/missions/today")).andExpect(status().isUnauthorized());
        User newcomer = users.saveAndFlush(User.kakao("newcomer"));
        mvc.perform(get("/api/missions/today").header("Authorization", "Bearer " + tokens.issue(newcomer).accessToken()))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("USER403"));
        mvc.perform(get("/health")).andExpect(status().isOk());
        mvc.perform(get("/swagger-ui/index.html")).andExpect(status().isOk());
        mvc.perform(get("/v3/api-docs")).andExpect(status().isOk())
                .andExpect(jsonPath("$.paths['/api/missions/today/verify'].post.summary").value("카메라 사진 색상 인증 (C102~C104)"))
                .andExpect(jsonPath("$.paths['/api/missions/today/verify'].post.responses['409']").exists())
                .andExpect(jsonPath("$.paths['/api/missions/today/verify'].post.responses['413']").exists());
    }

    @Test
    void centerForegroundSubjectPassesAndKeepsRepresentativeColorsWithinFive() throws Exception {
        String todayJson = mvc.perform(get("/api/missions/today").header("Authorization", authorization))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        String targetHex = mapper.readTree(todayJson).path("result").path("hexCode").asText();
        String bgHex = "#8E8E96".equalsIgnoreCase(targetHex) ? "#1E3A8A" : "#222222";

        // 100x100 배경 위에 중앙 20x20(전체 4% 미만, 중앙 50% 가이드 내 16%) 목표 색 사물 배치
        BufferedImage img = new BufferedImage(100, 100, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        g.setColor(new java.awt.Color(Integer.parseInt(bgHex.substring(1), 16)));
        g.fillRect(0, 0, 100, 100);
        g.setColor(new java.awt.Color(Integer.parseInt(targetHex.substring(1), 16)));
        g.fillRect(40, 40, 20, 20);
        g.dispose();
        var bytes = new ByteArrayOutputStream();
        ImageIO.write(img, "png", bytes);

        var file = new MockMultipartFile("image", "center-subject.png", "image/png", bytes.toByteArray());
        String verifyJson = mvc.perform(multipart("/api/missions/today/verify").file(file)
                        .header("Authorization", authorization))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result.isVerified").value(true))
                .andExpect(jsonPath("$.result.matchedIndex").isNumber())
                .andReturn().getResponse().getContentAsString();

        JsonNode result = mapper.readTree(verifyJson).path("result");
        int colorCount = result.path("representativeColors").size();
        int matchedIndex = result.path("matchedIndex").asInt();
        assertThat(colorCount).isBetween(1, 5);
        assertThat(matchedIndex).isBetween(1, colorCount);
    }
}
