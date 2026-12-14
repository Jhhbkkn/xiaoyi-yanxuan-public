package com.xiaoyi.yanxuan.security;

import com.xiaoyi.yanxuan.config.JwtProperties;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import java.nio.charset.StandardCharsets;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.Base64;
import java.util.Date;
import java.util.List;
import java.util.UUID;
import javax.crypto.SecretKey;
import org.springframework.stereotype.Service;

@Service
public class JwtService {
    private final JwtProperties properties;
    private final SecretKey key;
    private final org.springframework.jdbc.core.JdbcTemplate jdbc;

    public JwtService(JwtProperties properties, org.springframework.jdbc.core.JdbcTemplate jdbc) {
        this.jdbc = jdbc;
        this.properties = properties;
        byte[] decoded;
        try {
            decoded = Base64.getDecoder().decode(properties.secret());
        } catch (IllegalArgumentException exception) {
            decoded = properties.secret().getBytes(StandardCharsets.UTF_8);
        }
        this.key = Keys.hmacShaKeyFor(decoded);
    }

    public String createToken(UserPrincipal principal) {
        Instant now = Instant.now();
        int authVersion = principal.authVersion() != null ? principal.authVersion() : version(principal.id());
        return Jwts.builder()
                .id(UUID.randomUUID().toString())
                .subject(principal.getUsername())
                .claim("uid", principal.id())
                .claim("av", authVersion)
                .claim("roles", principal.roles())
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plusSeconds(properties.expiration())))
                .signWith(key)
                .compact();
    }

    public Claims parseClaims(String token) {
        return parse(token);
    }

    public String extractUsername(String token) {
        return parse(token).getSubject();
    }

    public boolean isValid(String token, UserPrincipal principal) {
        return isValid(parse(token), principal);
    }

    public boolean isValid(Claims claims, UserPrincipal principal) {
        Number tokenVersion = claims.get("av", Number.class);
        Number tokenUser = claims.get("uid", Number.class);
        Date expiration = claims.getExpiration();
        if (tokenUser == null || tokenUser.longValue() != principal.id()
                || !principal.getUsername().equals(claims.getSubject())
                || expiration == null || !expiration.after(new Date())) {
            return false;
        }
        int expectedVersion = principal.authVersion() != null ? principal.authVersion() : version(principal.id());
        if ((tokenVersion == null ? 0 : tokenVersion.intValue()) != expectedVersion) {
            return false;
        }
        // New tokens carry a jti and are checked for single-session revocation;
        // legacy tokens without jti transition smoothly until their natural expiration or auth_version bump.
        String jti = claims.getId();
        if (jti != null && !jti.isBlank() && isRevoked(jti)) {
            return false;
        }
        return true;
    }

    /** Revokes the current token when it carries a jti. Returns true if server-side revoked, false for legacy no-jti tokens. */
    public boolean revokeToken(String token, long expectedUserId) {
        if (token == null || token.isBlank()) {
            return false;
        }
        Claims claims;
        try {
            claims = parse(token);
        } catch (JwtException | IllegalArgumentException ignored) {
            return false;
        }
        Number tokenUser = claims.get("uid", Number.class);
        Date expiration = claims.getExpiration();
        String jti = claims.getId();
        if (tokenUser == null || tokenUser.longValue() != expectedUserId || expiration == null) {
            return false;
        }
        if (jti == null || jti.isBlank()) {
            return false;
        }
        Instant exp = expiration.toInstant();
        if (!exp.isAfter(Instant.now())) {
            return true;
        }
        jdbc.update(
                "INSERT INTO revoked_jwt_token(jti, user_id, expires_at) VALUES(?, ?, ?) "
                        + "ON DUPLICATE KEY UPDATE revoked_at = CURRENT_TIMESTAMP",
                jti, expectedUserId, Timestamp.from(exp));
        return true;
    }

    public long expirationSeconds() {
        return properties.expiration();
    }

    private boolean isRevoked(String jti) {
        Integer count = jdbc.queryForObject(
                "SELECT COUNT(*) FROM revoked_jwt_token WHERE jti = ? AND expires_at > CURRENT_TIMESTAMP",
                Integer.class, jti);
        return count != null && count > 0;
    }

    private int version(Long id) {
        List<Integer> versions = jdbc.queryForList("SELECT auth_version FROM app_user WHERE id=?", Integer.class, id);
        if (versions.isEmpty()) {
            throw new IllegalStateException("Missing auth_version for user " + id);
        }
        return versions.get(0) == null ? 0 : versions.get(0);
    }

    private Claims parse(String token) {
        return Jwts.parser().verifyWith(key).build().parseSignedClaims(token).getPayload();
    }
}
