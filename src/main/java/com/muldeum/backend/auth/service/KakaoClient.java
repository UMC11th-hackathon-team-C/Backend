package com.muldeum.backend.auth.service;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.muldeum.backend.global.exception.BusinessException;
import com.muldeum.backend.global.exception.ErrorCode;
import java.net.http.HttpClient;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

@Component
public class KakaoClient {
    private final RestClient client;
    private final long appId;
    private final String adminKey;

    public KakaoClient(@Value("${auth.kakao.base-url:https://kapi.kakao.com}") String baseUrl,
                       @Value("${auth.kakao.app-id:0}") long appId,
                       @Value("${auth.kakao.admin-key:}") String adminKey) {
        HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).build();
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(http);
        factory.setReadTimeout(Duration.ofSeconds(5));
        this.client = RestClient.builder().baseUrl(baseUrl).requestFactory(factory).build();
        this.appId = appId;
        this.adminKey = adminKey;
    }

    public void requireUnlinkConfigured() {
        if (appId <= 0 || adminKey.isBlank()) {
            throw new BusinessException(ErrorCode.KAKAO_UNLINK_UNAVAILABLE);
        }
    }

    public void unlink(String kakaoId) {
        requireUnlinkConfigured();
        var form = new LinkedMultiValueMap<String, String>();
        form.add("target_id_type", "user_id");
        form.add("target_id", kakaoId);
        try {
            KakaoUser result = client.post().uri("/v1/user/unlink")
                    .header(HttpHeaders.AUTHORIZATION, "KakaoAK " + adminKey)
                    .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                    .body(form).retrieve().body(KakaoUser.class);
            if (result == null || result.id() == null || !result.id().toString().equals(kakaoId)) {
                throw new BusinessException(ErrorCode.KAKAO_UNLINK_UNAVAILABLE);
            }
        } catch (RestClientResponseException e) {
            // 이미 해제된 연결은 성공으로 취급하여 DB 실패·서버 재시작 후에도 재시도 가능.
            if (e.getStatusCode().value() == 400) {
                try {
                    var error = new com.fasterxml.jackson.databind.ObjectMapper()
                            .readTree(e.getResponseBodyAsString());
                    if (error != null && error.path("code").asInt() == -101) {
                        return;
                    }
                } catch (com.fasterxml.jackson.core.JsonProcessingException ignored) {
                    // 카카오의 명시적인 미연결 응답 외 오류는 성공으로 숨기지 않음.
                }
            }
            throw new BusinessException(ErrorCode.KAKAO_UNLINK_UNAVAILABLE);
        } catch (RestClientException e) {
            throw new BusinessException(ErrorCode.KAKAO_UNLINK_UNAVAILABLE);
        }
    }

    public String verify(String token) {
        if (appId <= 0) {
            throw new BusinessException(ErrorCode.KAKAO_UNAVAILABLE);
        }
        try {
            TokenInfo info = client.get().uri("/v1/user/access_token_info")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                    .retrieve().body(TokenInfo.class);
            if (info == null || info.id() == null || info.id() <= 0
                    || info.appId() == null || info.appId() != appId
                    || info.expiresIn() == null || info.expiresIn() <= 0) {
                throw new BusinessException(ErrorCode.INVALID_KAKAO_TOKEN);
            }
            KakaoUser user = client.get().uri("/v2/user/me")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                    .retrieve().body(KakaoUser.class);
            if (user == null || !info.id().equals(user.id())) {
                throw new BusinessException(ErrorCode.INVALID_KAKAO_TOKEN);
            }
            return info.id().toString();
        } catch (RestClientResponseException e) {
            if (e.getStatusCode().value() == 401 || e.getStatusCode().value() == 403) {
                throw new BusinessException(ErrorCode.INVALID_KAKAO_TOKEN);
            }
            throw new BusinessException(ErrorCode.KAKAO_UNAVAILABLE);
        } catch (RestClientException e) {
            throw new BusinessException(ErrorCode.KAKAO_UNAVAILABLE);
        }
    }

    private record TokenInfo(Long id, @JsonProperty("app_id") Long appId,
                             @JsonProperty("expires_in") Long expiresIn) {
    }

    private record KakaoUser(Long id) {
    }
}
