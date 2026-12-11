package com.fitvenue.common.constant;

/**
 * HTTP Header 常量
 */
public final class HeaderConstants {

    private HeaderConstants() {
    }

    public static final String AUTHORIZATION = "Authorization";
    public static final String BEARER_PREFIX = "Bearer ";

    /** 网关解析 JWT 后透传的临时头（仅用于日志排查，服务内以 JWT 为准） */
    public static final String USER_ID = "X-User-Id";
    public static final String USER_NAME = "X-User-Name";
    public static final String ROLE = "X-User-Role";

    /** 全链路追踪 ID */
    public static final String TRACE_ID = "X-Trace-Id";

    /** 服务间内部调用令牌 */
    public static final String INNER_TOKEN = "X-Inner-Token";
}