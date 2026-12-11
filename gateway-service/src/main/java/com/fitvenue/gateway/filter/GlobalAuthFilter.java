package com.fitvenue.gateway.filter;

import com.fitvenue.common.auth.AuthProperties;
import com.fitvenue.common.auth.JwtUtil;
import com.fitvenue.common.constant.HeaderConstants;
import com.fitvenue.common.result.ErrorCode;
import com.fitvenue.common.util.JsonUtils;
import com.fitvenue.common.result.Result;
import io.jsonwebtoken.Claims;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.core.io.buffer.DataBuffer;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.http.server.reactive.ServerHttpResponse;
import org.springframework.stereotype.Component;
import org.springframework.util.AntPathMatcher;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.UUID;

import static cn.hutool.core.net.URLDecoder.decode;

/**
 * 网关全局过滤器
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class GlobalAuthFilter implements GlobalFilter, Ordered {

    private final AuthProperties authProperties;
    private final JwtUtil jwtUtil;
    private final AntPathMatcher pathMatcher = new AntPathMatcher();

    /**
     * 全局过滤器主流程：按"拒 inner → traceId → 清伪造头 → 白名单 → JWT"执行。
     */
    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        ServerHttpRequest request = exchange.getRequest();
        String path = normalizeAndResolvePath(request.getURI().getPath());

        // 1. 内部接口隔离：/inner/** 只允许服务间内网调用，不允许从网关进来
        if (isInnerPath(path)) {
            return reject(exchange, HttpStatus.FORBIDDEN, Result.fail(ErrorCode.FORBIDDEN, "禁止访问内部接口"));
        }

        // 2. traceId：优先透传上游的，否则生成并回写响应头
        String traceId = request.getHeaders().getFirst(HeaderConstants.TRACE_ID);
        if (traceId == null || traceId.isBlank()) {
            traceId = UUID.randomUUID().toString().replace("-", "");
        }
        exchange.getResponse().getHeaders().set(HeaderConstants.TRACE_ID, traceId);

        // 清理客户端可能伪造的内部与透传头
        ServerHttpRequest.Builder reqBuilder = request.mutate()
                .headers(headers -> {
                    headers.remove(HeaderConstants.INNER_TOKEN);
                    headers.remove(HeaderConstants.USER_ID);
                    headers.remove(HeaderConstants.USER_NAME);
                    headers.remove(HeaderConstants.ROLE);
                })
                .header(HeaderConstants.TRACE_ID, traceId);

        if (!authProperties.isEnabled() || isWhitelisted(path)) {
            return chain.filter(exchange.mutate().request(reqBuilder.build()).build());
        }

        // 4. JWT 校验：缺失、非 Bearer 前缀、签名不符、已过期统一按 401 处理
        String authorization = request.getHeaders().getFirst(HeaderConstants.AUTHORIZATION);
        String token = null;
        if (authorization != null && authorization.startsWith(HeaderConstants.BEARER_PREFIX)) {
            token = authorization.substring(HeaderConstants.BEARER_PREFIX.length());
        }
        Claims claims = token == null ? null : jwtUtil.parseToken(token);
        if (claims == null || claims.getSubject() == null) {
            return reject(exchange, HttpStatus.UNAUTHORIZED, Result.fail(ErrorCode.UNAUTHORIZED));
        }

        // 5. 校验通过：安全透传用户信息头（服务内以 JWT 为准，这里仅供下游日志排查）
        reqBuilder.header(HeaderConstants.USER_ID, claims.getSubject());
        String username = claims.get("username", String.class);
        if (username != null) {
            reqBuilder.header(HeaderConstants.USER_NAME, encodeHeaderValue(username));
        }
        String role = claims.get("role", String.class);
        if (role != null) {
            reqBuilder.header(HeaderConstants.ROLE, role);
        }
        return chain.filter(exchange.mutate().request(reqBuilder.build()).build());
    }

    private String normalizeAndResolvePath(String rawPath) {
        String p = normalizePath(rawPath);
        if (isInnerPath(p)) {
            return p;
        }
        String decoded;
        try {
            decoded = decode(rawPath == null ? "" : rawPath, StandardCharsets.UTF_8);
        } catch (Exception e) {
            decoded = rawPath == null ? "" : rawPath;
        }
        String normalizedDecoded = normalizePath(decoded);
        return isInnerPath(normalizedDecoded) ? normalizedDecoded : p;
    }

    private static String normalizePath(String path) {
        if (path == null || path.isEmpty()) {
            return "/";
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

    private static String encodeHeaderValue(String value) {
        for (int i = 0; i < value.length(); i++) {
            if (value.charAt(i) > 0x7F) {
                return URLEncoder.encode(value, StandardCharsets.UTF_8);
            }
        }
        return value;
    }

    /**
     * 白名单匹配
     */
    private boolean isWhitelisted(String path) {
        return authProperties.getWhitelist().stream()
                .anyMatch(pattern -> pathMatcher.match(pattern, path));
    }

    /**
     * 以 JSON 形式写回鉴权失败响应（401/403）并短路请求
     */
    private Mono<Void> reject(ServerWebExchange exchange, HttpStatus status, Result<?> result) {
        ServerHttpResponse response = exchange.getResponse();
        response.setStatusCode(status);
        response.getHeaders().setContentType(MediaType.APPLICATION_JSON);
        byte[] bytes = JsonUtils.toJson(result).getBytes(StandardCharsets.UTF_8);
        DataBuffer buffer = response.bufferFactory().wrap(bytes);
        return response.writeWith(Mono.just(buffer));
    }

    /**
     * 优先级设为 -100（值越小越先执行）：确保在任何路由转发过滤器之前完成鉴权，
     * 未授权请求直接短路，不产生转发与后端负载。
     */
    @Override
    public int getOrder() {
        return -100;
    }
}











