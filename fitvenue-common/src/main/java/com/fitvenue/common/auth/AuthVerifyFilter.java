package com.fitvenue.common.auth;

import com.fitvenue.common.constant.HeaderConstants;
import com.fitvenue.common.context.UserContext;
import com.fitvenue.common.result.ErrorCode;
import com.fitvenue.common.result.Result;
import com.fitvenue.common.util.JsonUtils;
import io.jsonwebtoken.Claims;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.util.AntPathMatcher;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.UUID;

/**
 * 服务内统一鉴权过滤器：三层纵深防御（/inner 内部令牌 / 白名单 / JWT）+ traceId 串联。
 */
@Slf4j
public class AuthVerifyFilter extends OncePerRequestFilter {

    private final AuthProperties authProperties;
    private final JwtUtil jwtUtil;
    private final AntPathMatcher pathMatcher = new AntPathMatcher();

    public AuthVerifyFilter(AuthProperties authProperties) {
        this(authProperties, new JwtUtil(authProperties));
    }

    public AuthVerifyFilter(AuthProperties authProperties, JwtUtil jwtUtil) {
        this.authProperties = authProperties;
        this.jwtUtil = jwtUtil;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String traceId = request.getHeader(HeaderConstants.TRACE_ID);
        if (traceId == null || traceId.isBlank()) {
            traceId = UUID.randomUUID().toString().replace("-", "");
        }
        MDC.put("traceId", traceId);
        response.setHeader(HeaderConstants.TRACE_ID, traceId);

        String path = resolvedPath(request);
        if (!authProperties.isEnabled()) {
            try {
                if (isInnerPath(path) && !isValidInnerToken(request.getHeader(HeaderConstants.INNER_TOKEN))) {
                    writeJson(response, HttpServletResponse.SC_FORBIDDEN, Result.fail(ErrorCode.FORBIDDEN, "禁止访问内部接口"));
                    return;
                }
                chain.doFilter(request, response);
            } finally {
                UserContext.clear();
                MDC.clear();
            }
            return;
        }
        try {
            if (isInnerPath(path)) {
                if (!isValidInnerToken(request.getHeader(HeaderConstants.INNER_TOKEN))) {
                    writeJson(response, HttpServletResponse.SC_FORBIDDEN, Result.fail(ErrorCode.FORBIDDEN, "禁止访问内部接口"));
                    return;
                }
                chain.doFilter(request, response);
                return;
            }

            if (isWhitelisted(path)) {
                chain.doFilter(request, response);
                return;
            }

            String token = extractToken(request);
            Claims claims = token == null ? null : jwtUtil.parseToken(token);
            if (claims == null) {
                writeJson(response, HttpServletResponse.SC_UNAUTHORIZED, Result.fail(ErrorCode.UNAUTHORIZED));
                return;
            }
            Long userId;
            try {
                userId = jwtUtil.getUserId(claims);
                if (userId == null) {
                    throw new NumberFormatException("null subject");
                }
            } catch (NumberFormatException e) {
                log.warn("JWT subject 非法，按未登录处理 traceId={}", MDC.get("traceId"));
                writeJson(response, HttpServletResponse.SC_UNAUTHORIZED, Result.fail(ErrorCode.UNAUTHORIZED));
                return;
            }
            UserContext.set(userId, claims.get("username", String.class), claims.get("role", String.class));
            chain.doFilter(request, response);
        } finally {
            UserContext.clear();
            MDC.clear();
        }
    }

    private String resolvedPath(HttpServletRequest request) {
        String servletPath = normalizePath(request.getServletPath());
        String rawUri = request.getRequestURI() == null ? "" : request.getRequestURI();
        String decodedUri = decodeSafely(rawUri);
        String doubleDecodedUri = normalizePath(decodeSafely(decodedUri));
        String normalizedUri = normalizePath(decodedUri);
        if (isInnerPath(servletPath)) {
            return servletPath;
        }
        if (isInnerPath(normalizedUri)) {
            return normalizedUri;
        }
        if (isInnerPath(doubleDecodedUri)) {
            return doubleDecodedUri;
        }
        return servletPath.isEmpty() ? normalizedUri : servletPath;
    }

    private static String decodeSafely(String input) {
        if (input == null || input.isEmpty()) {
            return "";
        }
        try {
            return URLDecoder.decode(input, StandardCharsets.UTF_8);
        } catch (Exception e) {
            return input;
        }
    }

    private static String normalizePath(String path) {
        if (path == null || path.isEmpty()) {
            return "";
        }
        String collapsed = path.replaceAll("/+", "/");
        try {
            String normalized = URI.create(collapsed).normalize().getPath();
            if (normalized != null && !normalized.isEmpty()) {
                return normalized.replaceAll("/+", "/");
            }
        } catch (IllegalArgumentException ignored) {
            // 非法字符回退到折叠后路径
        }
        return collapsed;
    }

    private static boolean isInnerPath(String path) {
        return "/inner".equals(path) || path.startsWith("/inner/");
    }

    private boolean isValidInnerToken(String provided) {
        String expected = authProperties.getInnerToken();
        if (expected == null || expected.isBlank() || provided == null || provided.isBlank()) {
            return false;
        }
        return MessageDigest.isEqual(
                expected.getBytes(StandardCharsets.UTF_8),
                provided.getBytes(StandardCharsets.UTF_8));
    }

    private boolean isWhitelisted(String path) {
        return authProperties.getWhitelist().stream().anyMatch(pattern -> pathMatcher.match(pattern, path));
    }

    private String extractToken(HttpServletRequest request) {
        String authorization = request.getHeader(HeaderConstants.AUTHORIZATION);
        if (authorization != null && authorization.startsWith(HeaderConstants.BEARER_PREFIX)) {
            return authorization.substring(HeaderConstants.BEARER_PREFIX.length());
        }
        return null;
    }

    private void writeJson(HttpServletResponse response, int status, Result<?> result) throws IOException {
        response.setStatus(status);
        response.setContentType("application/json;charset=UTF-8");
        response.getWriter().write(JsonUtils.toJson(result));
    }
}