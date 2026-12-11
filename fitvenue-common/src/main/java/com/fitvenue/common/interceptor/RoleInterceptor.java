package com.fitvenue.common.interceptor;

import com.fitvenue.common.annotation.RequireRole;
import com.fitvenue.common.context.UserContext;
import com.fitvenue.common.exception.BusinessException;
import com.fitvenue.common.result.ErrorCode;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;

import java.util.Arrays;

/**
 * 角色拦截器：在 Controller 方法执行前读取 {@link RequireRole} 注解并校验当前用户角色，
 * 管理端接口（/api/admin/**）用 "ADMIN" 一行注解即可完成权限声明，避免散落 if 判断。
 * 注册于 CommonWebConfig，运行依赖 AuthVerifyFilter 已填充的 UserContext。
 */
public class RoleInterceptor implements HandlerInterceptor {

    /**
     * 校验流程：非 Controller 方法（静态资源等）直接放行 → 方法注解优先、类注解兜底读取规则 →
     * 未登录抛 401（正常不该发生，JWT 过滤器已拦截）→ 角色不在允许列表抛 403。
     * 抛 BusinessException 而非直接写响应：交给 GlobalExceptionHandler 统一转 Result，保持出口一致。
     */
    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        // 静态资源、错误页等 handler 不是 HandlerMethod，没有注解可言，直接放行
        if (!(handler instanceof HandlerMethod handlerMethod)) {
            return true;
        }
        // 方法上的注解优先于类上的注解：允许类级统一声明 + 方法级个别放宽/收紧
        RequireRole requireRole = handlerMethod.getMethodAnnotation(RequireRole.class);
        if (requireRole == null) {
            requireRole = handlerMethod.getBeanType().getAnnotation(RequireRole.class);
        }
        // 没有声明 @RequireRole 的接口只要求登录，不要求特定角色
        if (requireRole == null) {
            return true;
        }
        if (UserContext.get() == null) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED);
        }
        String role = UserContext.getRole();
        boolean allowed = role != null && Arrays.asList(requireRole.value()).contains(role);
        if (!allowed) {
            throw new BusinessException(ErrorCode.FORBIDDEN);
        }
        return true;
    }
}