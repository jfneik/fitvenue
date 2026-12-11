package com.fitvenue.common.feign;

import com.fitvenue.common.auth.AuthProperties;
import com.fitvenue.common.constant.HeaderConstants;
import com.fitvenue.common.context.UserContext;
import feign.RequestInterceptor;
import feign.RequestTemplate;
import lombok.RequiredArgsConstructor;
import org.slf4j.MDC;

/**
 * Feign 公共拦截器：所有服务间调用发出前自动补齐三类请求头，
 * 与服务端的 AuthVerifyFilter（/inner/** 校验 X-Inner-Token）、traceId 串联约定一一对应。
 * 透传内容与理由：
 * 1. X-Inner-Token——内部接口的准入凭证，替代用户 JWT（服务间调用没有用户上下文）；
 * 2. X-Trace-Id——从 MDC 取当前链路 ID 传给下游，跨服务日志可以按 traceId 串成一条完整调用链；
 * 3. X-User-Id / X-User-Name / X-User-Role——把发起调用的用户身份带给下游，
 *    供下游日志与审计参考（下游 /inner/** 接口不做 JWT 校验，不据此做鉴权，安全语义不变）。
 */
@RequiredArgsConstructor
public class FeignCommonInterceptor implements RequestInterceptor {

    private final AuthProperties authProperties;

    /**
     * Feign 发送请求前回调，往模板里写入内部令牌、traceId 与当前用户信息。
     * 三段都是"有才带"：traceId 只在已进入过过滤器（MDC 有值）时透传；
     * 用户信息只在存在登录上下文时透传——定时任务、MQ 消费线程发起的 Feign 调用
     * 没有 UserContext，此时不写这些头，避免出现 "null" 字符串污染下游日志。
     */
    @Override
    public void apply(RequestTemplate template) {
        template.header(HeaderConstants.INNER_TOKEN, authProperties.getInnerToken());
        String traceId = MDC.get("traceId");
        if (traceId != null && !traceId.isBlank()) {
            template.header(HeaderConstants.TRACE_ID, traceId);
        }
        if (UserContext.get() != null) {
            // 逐字段判空再加头：任一字段缺失时不写该头，避免 String.valueOf(null) 产生 "null" 字符串污染下游日志
            if (UserContext.getUserId() != null) {
                template.header(HeaderConstants.USER_ID, String.valueOf(UserContext.getUserId()));
            }
            if (UserContext.getUsername() != null) {
                template.header(HeaderConstants.USER_NAME, UserContext.getUsername());
            }
            if (UserContext.getRole() != null) {
                template.header(HeaderConstants.ROLE, UserContext.getRole());
            }
        }
    }
}