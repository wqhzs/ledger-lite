package com.ledgerlite.security;

import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.JwtParser;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.nio.ByteBuffer;
import java.time.Instant;
import java.util.Base64;
import java.util.Date;
import java.util.UUID;

@Component
public class SessionTokens {
    static final String COOKIE_NAME = "LEDGER-SESSION";

    private final SecretKey signingKey;
    private final JwtParser parser;
    private final boolean secureCookies;

    SessionTokens(@Value("${ledger.security.jwt-signing-key}") String encodedKey,
                  @Value("${ledger.security.secure-cookies}") boolean secureCookies) {
        try {
            byte[] key = Base64.getDecoder().decode(encodedKey);
            if (key.length != 32) {
                throw new IllegalArgumentException();
            }
            signingKey = Keys.hmacShaKeyFor(key);
        } catch (IllegalArgumentException | JwtException exception) {
            throw new IllegalStateException("LEDGER_JWT_SIGNING_KEY must encode exactly 32 bytes in Base64");
        }
        // 验签只接受当前签发使用的 HS256 算法。
        parser = Jwts.parser().verifyWith(signingKey).sig().clear().add(Jwts.SIG.HS256).and().build();
        this.secureCookies = secureCookies;
    }

    public String issue(UUID sessionId, Instant issuedAt, Instant expiresAt) {
        return Jwts.builder()
                .id(sessionId.toString())
                .issuedAt(Date.from(issuedAt))
                .expiration(Date.from(expiresAt))
                .signWith(signingKey, Jwts.SIG.HS256)
                .compact();
    }

    UUID readSessionId(String token) {
        try {
            var claims = parser.parseSignedClaims(token).getPayload();
            String id = claims.getId();
            return id == null || claims.getExpiration() == null ? null : UUID.fromString(id);
        } catch (JwtException | IllegalArgumentException exception) {
            return null;
        }
    }

    public ResponseCookie cookie(String token, Instant expiresAt) {
        return cookie(token, Math.max(0, expiresAt.getEpochSecond() - Instant.now().getEpochSecond()));
    }

    public ResponseCookie expiredCookie() {
        return cookie("", 0);
    }

    private ResponseCookie cookie(String token, long maxAge) {
        return ResponseCookie.from(COOKIE_NAME, token)
                .path("/api")
                .httpOnly(true)
                .secure(secureCookies)
                .sameSite("Lax")
                .maxAge(maxAge)
                .build();
    }

    // JWT 中的会话标识使用 UUID 字符串，数据库用 BINARY(16) 存储同一个值。
    public static byte[] toBytes(UUID sessionId) {
        return ByteBuffer.allocate(16)
                .putLong(sessionId.getMostSignificantBits())
                .putLong(sessionId.getLeastSignificantBits())
                .array();
    }
}
