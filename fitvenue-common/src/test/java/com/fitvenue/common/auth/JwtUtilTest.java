package com.fitvenue.common.auth;

import io.jsonwebtoken.Claims;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * JwtUtil 单元测试：只覆盖签发/解析的纯逻辑，不启动 Spring 上下文。
 */
class JwtUtilTest {

    private static final String SECRET = "fitvenue-jwt-secret-please-change-in-production-2026";

    private AuthProperties properties;
    private JwtUtil jwtUtil;

    @BeforeEach
    void setUp() {
        properties = new AuthProperties();
        properties.setSecret(SECRET);
        properties.setExpireHours(24);
        jwtUtil = new JwtUtil(properties);
    }

    @Test
    @DisplayName("合法 token：解析出用户 ID、用户名与角色")
    void shouldParseValidToken() {
        String token = jwtUtil.createToken(42L, "demo", "USER");

        Claims claims = jwtUtil.parseToken(token);

        assertEquals(42L, jwtUtil.getUserId(claims).longValue());
        assertEquals("demo", jwtUtil.getUsername(claims));
        assertEquals("USER", jwtUtil.getRole(claims));
    }

    @Test
    @DisplayName("过期 token：有效期为负时签发即过期，解析返回 null")
    void shouldRejectExpiredToken() {
        properties.setExpireHours(-1);
        String token = jwtUtil.createToken(42L, "demo", "USER");

        assertNull(jwtUtil.parseToken(token));
    }

    @Test
    @DisplayName("篡改 token：签名被改动后解析返回 null")
    void shouldRejectTamperedToken() {
        String token = jwtUtil.createToken(42L, "demo", "USER");
        String[] parts = token.split("\\.");
        char first = parts[2].charAt(0);
        parts[2] = (first == 'A' ? 'B' : 'A') + parts[2].substring(1);

        assertNull(jwtUtil.parseToken(String.join(".", parts)));
    }

    @Test
    @DisplayName("格式非法：非三段式字符串解析返回 null")
    void shouldRejectMalformedToken() {
        assertNull(jwtUtil.parseToken("not-a-jwt"));
    }

    @Test
    @DisplayName("密钥不一致：用另一密钥签发的 token 解析返回 null")
    void shouldRejectTokenSignedWithAnotherSecret() {
        AuthProperties other = new AuthProperties();
        other.setSecret("another-secret-with-at-least-32-bytes-for-hs256");
        other.setExpireHours(24);
        String token = new JwtUtil(other).createToken(42L, "demo", "USER");

        assertNull(jwtUtil.parseToken(token));
    }
}
