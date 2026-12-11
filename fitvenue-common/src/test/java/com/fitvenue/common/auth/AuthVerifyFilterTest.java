package com.fitvenue.common.auth;

import com.fitvenue.common.constant.HeaderConstants;
import com.fitvenue.common.context.UserContext;
import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AuthVerifyFilterTest {

    private AuthProperties props;
    private JwtUtil jwtUtil;
    private AuthVerifyFilter filter;

    @BeforeEach
    void setUp() {
        props = new AuthProperties();
        props.setEnabled(true);
        props.setSecret("fitvenue-jwt-secret-please-change-in-production-2026");
        props.setInnerToken("test-inner-secret");
        props.setExpireHours(24);
        props.setWhitelist(List.of("/api/venue/**"));
        jwtUtil = new JwtUtil(props);
        filter = new AuthVerifyFilter(props, jwtUtil);
    }

    @Test
    @DisplayName("内部接口路径变体（双斜杠/编码/无尾斜杠）缺令牌时一律 403")
    void shouldRejectInnerVariantsWithoutToken() throws Exception {
        for (String uri : List.of("/inner/user/1", "//inner/user/1", "/inn%65r/user/1", "/inner")) {
            MockHttpServletRequest req = new MockHttpServletRequest("GET", uri);
            MockHttpServletResponse resp = new MockHttpServletResponse();
            filter.doFilter(req, resp, (r, s) -> {
                throw new AssertionError("Should not reach chain for " + uri);
            });
            assertEquals(403, resp.getStatus(), "Expected 403 for " + uri);
        }
    }

    @Test
    @DisplayName("内部接口携带正确令牌放行")
    void shouldAllowInnerWithValidToken() throws Exception {
        MockHttpServletRequest req = new MockHttpServletRequest("GET", "/inner/user/1");
        req.addHeader(HeaderConstants.INNER_TOKEN, "test-inner-secret");
        MockHttpServletResponse resp = new MockHttpServletResponse();
        boolean[] called = {false};
        FilterChain chain = (r, s) -> called[0] = true;

        filter.doFilter(req, resp, chain);

        assertTrue(called[0]);
        assertEquals(200, resp.getStatus());
        assertNotNull(resp.getHeader(HeaderConstants.TRACE_ID));
    }

    @Test
    @DisplayName("鉴权总开关关闭时依然保护 /inner/**")
    void shouldStillProtectInnerWhenAuthDisabled() throws Exception {
        props.setEnabled(false);
        MockHttpServletRequest req = new MockHttpServletRequest("GET", "/inner/slots/lock");
        MockHttpServletResponse resp = new MockHttpServletResponse();

        filter.doFilter(req, resp, (r, s) -> {
            throw new AssertionError("Should not bypass inner token check");
        });

        assertEquals(403, resp.getStatus());
    }

    @Test
    @DisplayName("合法 JWT 写入 UserContext 并在结束后清理")
    void shouldPopulateAndClearUserContextForValidJwt() throws Exception {
        String token = jwtUtil.createToken(7L, "alice", "ADMIN");
        MockHttpServletRequest req = new MockHttpServletRequest("GET", "/api/order/my");
        req.addHeader(HeaderConstants.AUTHORIZATION, HeaderConstants.BEARER_PREFIX + token);
        MockHttpServletResponse resp = new MockHttpServletResponse();
        AtomicReference<Long> seenId = new AtomicReference<>();

        filter.doFilter(req, resp, (r, s) -> seenId.set(UserContext.getUserId()));

        assertEquals(7L, seenId.get());
        assertNull(UserContext.get());
    }

    @Test
    @DisplayName("白名单接口无需 JWT 直接放行")
    void shouldPassWhitelistedPath() throws Exception {
        MockHttpServletRequest req = new MockHttpServletRequest("GET", "/api/venue/hot");
        MockHttpServletResponse resp = new MockHttpServletResponse();
        boolean[] called = {false};

        filter.doFilter(req, resp, (r, s) -> called[0] = true);

        assertTrue(called[0]);
        assertEquals(200, resp.getStatus());
    }
}
