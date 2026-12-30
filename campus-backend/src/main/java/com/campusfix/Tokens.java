package com.campusfix;

import io.jsonwebtoken.*;
import io.jsonwebtoken.security.Keys;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.time.*;
import java.util.*;
import javax.crypto.SecretKey;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
class Tokens {
    private static final SecureRandom RANDOM = new SecureRandom();
    private final SecretKey key;
    private final JwtParser parser;
    private final Duration accessTtl;

    Tokens(@Value("${campus.jwt-secret}") String secret, @Value("${campus.access-ttl}") Duration ttl) {
        key = Keys.hmacShaKeyFor(Base64.getDecoder().decode(secret));
        accessTtl = ttl;
        parser = Jwts.parser().verifyWith(key).requireIssuer("campusfix").requireAudience("campus-api")
            .build();
    }

    AuthDtos.Session issue(User user, UUID sid, Instant end) {
        Instant now = Instant.now();
        Instant expiration = now.plus(accessTtl).isBefore(end) ? now.plus(accessTtl) : end;
        String jwt = Jwts.builder().issuer("campusfix").audience().add("campus-api").and()
            .subject(user.id.toString()).id(UUID.randomUUID().toString()).issuedAt(Date.from(now))
            .expiration(Date.from(expiration)).claim("sid", sid.toString()).claim("role", user.role.name())
            .signWith(key, Jwts.SIG.HS256).compact();
        return new AuthDtos.Session(jwt, expiration, AuthDtos.UserView.of(user));
    }

    Claims verify(String jwt) {
        Jws<Claims> signed = parser.parseSignedClaims(jwt);
        if (!Jwts.SIG.HS256.getId().equals(signed.getHeader().getAlgorithm()))
            throw new JwtException("Unexpected signing algorithm");
        Claims claims = signed.getPayload();
        if (claims.getExpiration() == null) throw new JwtException("Missing expiry");
        return claims;
    }

    static String random() {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    static String hash(String token) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                .digest(token.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException(impossible);
        }
    }
}
