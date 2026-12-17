package com.muldeum.backend.auth.service;

import com.muldeum.backend.auth.dto.LoginResponse;
import com.muldeum.backend.user.entity.User;
import java.time.Instant;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.stereotype.Service;

@Service
public class TokenService {
    private final JwtEncoder encoder;
    private final long ttl;

    public TokenService(JwtEncoder encoder, @Value("${auth.jwt.ttl-seconds:3600}") long ttl) {
        if (ttl < 60 || ttl > 86400) {
            throw new IllegalArgumentException("JWT TTL must be between 60 and 86400 seconds");
        }
        this.encoder = encoder;
        this.ttl = ttl;
    }

    public LoginResponse issue(User user) {
        Instant now = Instant.now();
        JwtClaimsSet claims = JwtClaimsSet.builder().issuer("muldeum")
                .subject(user.getId().toString()).issuedAt(now).expiresAt(now.plusSeconds(ttl)).build();
        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
        String token = encoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
        return new LoginResponse(token, "Bearer", ttl, user.getNickname() == null);
    }
}
