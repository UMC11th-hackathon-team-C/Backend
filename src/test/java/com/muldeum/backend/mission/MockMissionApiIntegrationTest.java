package com.muldeum.backend.mission;

import com.muldeum.backend.auth.service.TokenService;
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
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
        "auth.jwt.secret=mock-api-test-secret-at-least-32-bytes-long",
        "spring.datasource.url=jdbc:h2:mem:mock-api-test;MODE=MySQL;DATABASE_TO_LOWER=TRUE",
        "spring.jpa.hibernate.ddl-auto=create-drop"
})
@AutoConfigureMockMvc
class MockMissionApiIntegrationTest {
    @Autowired MockMvc mvc;
    @Autowired UserRepository users;
    @Autowired TokenService tokens;
    private String authorization;

    @BeforeEach
    void setup() {
        users.deleteAll();
        User user = User.kakao("mock-review-user");
        user.setInitialNickname("검증회원");
        authorization = "Bearer " + tokens.issue(users.saveAndFlush(user)).accessToken();
    }

    private byte[] image(String format) throws Exception {
        var bytes = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(2, 2, BufferedImage.TYPE_INT_RGB), format, bytes);
        return bytes.toByteArray();
    }

    @Test
    void normalMockEndpointsWorkWithActualJwt() throws Exception {
        for (String path : List.of("/api/missions/today", "/api/collections/monthly?year=2026&month=12",
                "/api/collections/99", "/api/colors", "/api/colors/6")) {
            mvc.perform(get(path).header("Authorization", authorization))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.code").value("COMMON200"));
        }
        mvc.perform(delete("/api/collections/99/photo").header("Authorization", authorization))
                .andExpect(status().isOk()).andExpect(jsonPath("$.result.deleted").value(true));
        mvc.perform(post("/api/colors/mix").header("Authorization", authorization)
                        .contentType("application/json").content("{\"firstColorId\":1,\"secondColorId\":5}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.result.canMixToday").value(false));
    }

    @Test
    void validPngAndJpegSupportMockSuccessAndFailure() throws Exception {
        for (String format : List.of("png", "jpeg")) {
            var file = new MockMultipartFile("image", "photo." + format, "image/" + format, image(format));
            mvc.perform(multipart("/api/missions/today/verify").file(file).header("Authorization", authorization))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.result.isVerified").value(true));
            mvc.perform(multipart("/api/missions/today/verify").file(file).param("mockSuccess", "false")
                            .header("Authorization", authorization))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.result.isVerified").value(false))
                    .andExpect(jsonPath("$.result.photoUrl").isEmpty());
        }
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
                        .file(new MockMultipartFile("other", "photo.png", "image/png", image("png")))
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
                new MockMultipartFile("image", "wrong.jpg", "image/jpeg", image("png")),
                new MockMultipartFile("image", "broken.png", "image/png", new byte[]{(byte) 137, 80, 78, 71}))) {
            mvc.perform(multipart("/api/missions/today/verify").file(file).header("Authorization", authorization))
                    .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("COMMON400"));
        }
    }

    @Test
    void rejectsOversizedImageWith413() throws Exception {
        var file = new MockMultipartFile("image", "large.png", "image/png", new byte[10 * 1024 * 1024 + 1]);
        mvc.perform(multipart("/api/missions/today/verify").file(file).header("Authorization", authorization))
                .andExpect(status().isPayloadTooLarge()).andExpect(jsonPath("$.code").value("COMMON413"));
    }

    @Test
    void invalidMockFlagAndMixRequestReturn400() throws Exception {
        mvc.perform(multipart("/api/missions/today/verify")
                        .file(new MockMultipartFile("image", "valid.png", "image/png", image("png")))
                        .param("mockSuccess", "oops").header("Authorization", authorization))
                .andExpect(status().isBadRequest());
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
                .andExpect(jsonPath("$.paths['/api/missions/today/verify'].post.summary").value("카메라 사진 색상 인증 Mock (C102~C104)"))
                .andExpect(jsonPath("$.paths['/api/missions/today/verify'].post.responses['413']").exists());
    }
}
