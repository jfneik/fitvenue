package com.fitvenue.common.auth;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import lombok.RequiredArgsConstructor;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * JWT 工具：登录时签发，网关边缘鉴权与各服务内二次校验均用它解析（共享同一密钥，HS256 对称加密）。
 * 由 AuthCommonConfig 以 @Bean 注册（勿再加 @Component，避免双注册冲突）。
 * 密钥与有效期统一从 {@link AuthProperties} 读取，本地 yml 提供兜底默认值，生产经 Nacos 覆盖。
 */
@RequiredArgsConstructor
public class JwtUtil {

    private final AuthProperties authProperties;

    /**
     * 构造 HS256 签名密钥。每次调用都重建一次 SecretKey，签发/解析频率低，可接受；
     * 好处是密钥在配置刷新后即时生效，无需额外刷新逻辑。
     */
    private SecretKey key() {
        return Keys.hmacShaKeyFor(authProperties.getSecret().getBytes(StandardCharsets.UTF_8));
    }

    /**
     * 签发 token：subject=用户ID，claims 携带用户名与角色（下游据此填充 UserContext / 做角色判断）。
     * 同时写入 jti（随机 UUID）保证每个 token 唯一，便于日志排查与将来扩展黑名单。
     * 有效期 expireHours 为小时粒度，过期即解析失败，由调用方返回 401 重新登录。
     */
    public String createToken(Long userId, String username, String role) {
        if (userId == null) {
            throw new IllegalArgumentException("userId must not be null");
        }
        long now = System.currentTimeMillis();
        long expire = now + authProperties.getExpireHours() * 3600_000L;
        Map<String, Object> extra = new HashMap<>(4);
        if (username != null) {
            extra.put("username", username);
        }
        if (role != null) {
            extra.put("role", role);
        }
        return Jwts.builder()
                .id(UUID.randomUUID().toString())
                .subject(String.valueOf(userId))
                .claims(extra)
                .issuedAt(new Date(now))
                .expiration(new Date(expire))
                .signWith(key())
                .compact();
    }

    /**
     * 解析 token，非法或过期返回 null（调用方据此返回 401）。
     */
    public Claims parseToken(String token) {
        if (token == null || token.isBlank()) {
            return null;
        }
        try {
            return Jwts.parser()
                    .verifyWith(key())
                    .build()
                    .parseSignedClaims(token)
                    .getPayload();
        } catch (Exception e) {
            return null;
        }
    }

    public Long getUserId(Claims claims) {
        if (claims == null || claims.getSubject() == null) {
            return null;
        }
        return Long.valueOf(claims.getSubject());
    }

    public String getUsername(Claims claims) {
        return claims == null ? null : claims.get("username", String.class);
    }

    public String getRole(Claims claims) {
        return claims == null ? null : claims.get("role", String.class);
    }
}