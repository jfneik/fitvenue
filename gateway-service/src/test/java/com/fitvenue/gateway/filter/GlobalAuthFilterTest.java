package com.fitvenue.gateway.filter;

import com.fitvenue.common.auth.AuthProperties;
import com.fitvenue.common.auth.JwtUtil;
import com.fitvenue.common.constant.HeaderConstants;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

class GlobalAuthFilterTest {

    private JwtUtil jwtUtil;
    private GlobalAuthFilter filter;

    @BeforeEach
    void setUp() {
        AuthProperties props = new AuthProperties();
        props.setEnabled(true);
        props.setSecret("fitvenue-jwt-secret-please-change-in-production-2026");
        props.setExpireHours(24);
        props.setWhitelist(List.of("/api/venue/**"));
        jwtUtil = new JwtUtil(props);
        filter = new GlobalAuthFilter(props, jwtUtil);
    }

    @Test
    @DisplayName("内部接口路径与双斜杠变体在网关一律 403 拒绝")
    void shouldRejectInnerPaths() {
        for (String uri : List.of("/inner/user/1", "http://localhost:8080//inner/user/1", "/inner")) {
            MockServerWebExchange exchange = MockServerWebExchange.from(MockServerHttpRequest.get(uri));
            filter.filter(exchange, ex -> Mono.error(new AssertionError("Should not forward"))).block();
            assertEquals(HttpStatus.FORBIDDEN, exchange.getResponse().getStatusCode(), "Expected 403 for " + uri);
        }
    }

    @Test
    @DisplayName("白名单放行时剥离外部伪造的内部与用户透传头")
    void shouldStripForgedHeadersOnWhitelist() {
        MockServerHttpRequest req = MockServerHttpRequest.get("/api/venue/hot")
                .header(HeaderConstants.INNER_TOKEN, "evil")
                .header(HeaderConstants.USER_ID, "999")
                .header(HeaderConstants.ROLE, "ADMIN")
                .build();
        MockServerWebExchange exchange = MockServerWebExchange.from(req);
        AtomicReference<ServerWebExchange> forwarded = new AtomicReference<>();

        filter.filter(exchange, ex -> {
            forwarded.set(ex);
            return Mono.empty();
        }).block();

        assertNotNull(forwarded.get());
        assertNull(forwarded.get().getRequest().getHeaders().getFirst(HeaderConstants.INNER_TOKEN));
        assertNull(forwarded.get().getRequest().getHeaders().getFirst(HeaderConstants.USER_ID));
        assertNull(forwarded.get().getRequest().getHeaders().getFirst(HeaderConstants.ROLE));
        assertNotNull(exchange.getResponse().getHeaders().getFirst(HeaderConstants.TRACE_ID));
    }

    @Test
    @DisplayName("合法 JWT 透传用户信息并对非 ASCII 用户名做安全编码")
    void shouldForwardValidJwtWithEncodedUnicodeUsername() {
        String token = jwtUtil.createToken(11L, "球友小明", "USER");
        MockServerHttpRequest req = MockServerHttpRequest.get("/api/order/my")
                .header(HeaderConstants.AUTHORIZATION, HeaderConstants.BEARER_PREFIX + token)
                .build();
        MockServerWebExchange exchange = MockServerWebExchange.from(req);
        AtomicReference<ServerWebExchange> forwarded = new AtomicReference<>();

        filter.filter(exchange, ex -> {
            forwarded.set(ex);
            return Mono.empty();
        }).block();

        assertEquals("11", forwarded.get().getRequest().getHeaders().getFirst(HeaderConstants.USER_ID));
        assertEquals("USER", forwarded.get().getRequest().getHeaders().getFirst(HeaderConstants.ROLE));
        String forwardedName = forwarded.get().getRequest().getHeaders().getFirst(HeaderConstants.USER_NAME);
        assertNotNull(forwardedName);
        assertTrueAscii(forwardedName);
    }

    private void assertTrueAscii(String s) {
        for (int i = 0; i < s.length(); i++) {
            if (s.charAt(i) > 0x7F) {
                throw new AssertionError("Non-ASCII char in header: " + s);
            }
        }
    }
}
