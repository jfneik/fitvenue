package com.fitvenue.common.context;

/**
 * 当前登录用户上下文：AuthVerifyFilter 从 JWT 解析后写入，请求结束自动清理。
 * 基于 ThreadLocal 实现——Servlet 容器一个请求绑定一个线程，业务代码任何层级
 * 都能通过静态方法拿到当前用户，避免 userId 在方法间层层透传。
 * 注意：只能在请求线程内使用；线程池异步任务需先在主线程取出再显式传递。
 */
public final class UserContext {

    private static final ThreadLocal<CurrentUser> HOLDER = new ThreadLocal<>();

    private UserContext() {
    }

    /**
     * 写入当前用户（过滤器 JWT 校验通过后调用）；请求结束时必须配对调用 {@link #clear()}，
     * 否则线程复用会导致下一个请求读到上一个用户的身份
     */
    public static void set(Long userId, String username, String role) {
        HOLDER.set(new CurrentUser(userId, username, role));
    }

    /**
     * 取完整用户信息；未登录（白名单/内部调用/异步线程）返回 null，
     * 调用方判断空指针时以此为准
     */
    public static CurrentUser get() {
        return HOLDER.get();
    }

    /** 取当前用户 ID，未登录返回 null；Service 层据此做"本人才能操作"等归属校验 */
    public static Long getUserId() {
        CurrentUser user = HOLDER.get();
        return user == null ? null : user.userId();
    }

    /** 取当前用户名，未登录返回 null，主要用于日志与展示 */
    public static String getUsername() {
        CurrentUser user = HOLDER.get();
        return user == null ? null : user.username();
    }

    /** 取当前角色（USER/ADMIN），未登录返回 null；配合 RoleInterceptor 做管理端鉴权 */
    public static String getRole() {
        CurrentUser user = HOLDER.get();
        return user == null ? null : user.role();
    }

    /** 是否管理员，等价于 role=ADMIN；供需要简单判断的场景使用，未登录返回 false */
    public static boolean isAdmin() {
        return "ADMIN".equals(getRole());
    }

    /** 清理 ThreadLocal，防止容器线程复用导致的身份串号；过滤器 finally 中必须调用 */
    public static void clear() {
        HOLDER.remove();
    }

    /**
     * 当前用户值对象（不可变 record）：userId/username/role 与 JWT claims 一一对应
     */
    public record CurrentUser(Long userId, String username, String role) {
    }
}