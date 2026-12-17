package com.muldeum.backend.auth.service;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.muldeum.backend.global.exception.BusinessException;
import com.muldeum.backend.global.exception.ErrorCode;
import java.net.http.HttpClient;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

@Component
public class KakaoClient {
    private final RestClient client;
    private final long appId;

    public KakaoClient(@Value("${auth.kakao.base-url:https://kapi.kakao.com}") String baseUrl,
                       @Value("${auth.kakao.app-id:0}") long appId) {
        HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).build();
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(http);
        factory.setReadTimeout(Duration.ofSeconds(5));
        this.client = RestClient.builder().baseUrl(baseUrl).requestFactory(factory).build();
        this.appId = appId;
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
