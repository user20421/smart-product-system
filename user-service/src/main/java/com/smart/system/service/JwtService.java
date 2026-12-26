package com.smart.system.service;

import com.auth0.jwt.JWT;
import com.auth0.jwt.JWTVerifier;
import com.auth0.jwt.algorithms.Algorithm;
import com.auth0.jwt.interfaces.DecodedJWT;
import com.smart.system.controller.response.UserProfileResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

@Service
public class JwtService {

    private static final String SESSION_PREFIX = "auth:access:";

    private final StringRedisTemplate redisTemplate;
    private final Algorithm algorithm;
    private final JWTVerifier verifier;
    private final String issuer;
    private final String audience;
    private final long expiresSeconds;

    public JwtService(
            StringRedisTemplate redisTemplate,
            @Value("${security.jwt.secret}") String secret,
            @Value("${security.jwt.issuer}") String issuer,
            @Value("${security.jwt.audience}") String audience,
            @Value("${security.jwt.expires-seconds}") long expiresSeconds
    ) {
        this.redisTemplate = redisTemplate;
        this.algorithm = Algorithm.HMAC256(secret);
        this.verifier = JWT.require(algorithm).withIssuer(issuer).withAudience(audience).build();
        this.issuer = issuer;
        this.audience = audience;
        this.expiresSeconds = expiresSeconds;
    }

    public String createToken(UserProfileResponse user) {
        String tokenId = UUID.randomUUID().toString();
        Instant now = Instant.now();
        String token = JWT.create()
                .withJWTId(tokenId)
                .withSubject(String.valueOf(user.id()))
                .withIssuer(issuer)
                .withAudience(audience)
                .withIssuedAt(now)
                .withExpiresAt(now.plusSeconds(expiresSeconds))
                .withClaim("username", user.username())
                .withClaim("roles", user.roles())
                .withClaim("permissions", user.permissions())
                .sign(algorithm);

        redisTemplate.opsForValue().set(
                sessionKey(tokenId),
                String.valueOf(user.id()),
                Duration.ofSeconds(expiresSeconds)
        );
        return token;
    }

    public DecodedJWT verify(String token) {
        return verifier.verify(token);
    }

    public boolean isSessionActive(DecodedJWT jwt) {
        String userId = redisTemplate.opsForValue().get(sessionKey(jwt.getId()));
        return userId != null && userId.equals(jwt.getSubject());
    }

    public void revokeSession(DecodedJWT jwt) {
        redisTemplate.delete(sessionKey(jwt.getId()));
    }

    public long getExpiresSeconds() {
        return expiresSeconds;
    }

    private String sessionKey(String tokenId) {
        return SESSION_PREFIX + tokenId;
    }
}
