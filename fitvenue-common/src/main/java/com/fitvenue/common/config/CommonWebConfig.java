package com.fitvenue.common.config;

import com.fitvenue.common.auth.AuthProperties;
import com.fitvenue.common.auth.AuthVerifyFilter;
import com.fitvenue.common.auth.JwtUtil;
import com.fitvenue.common.interceptor.RoleInterceptor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * Servlet Web 公共配置：注册服务内鉴权过滤器与角色拦截器。
 * 仅在 Servlet 环境装配（网关是 WebFlux，没有 FilterRegistrationBean 这套 Servlet API，
 * 不加载本类，避免 ClassNotFound；网关侧的对应能力由 GlobalAuthFilter 提供）。
 */
@Configuration
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
public class CommonWebConfig {

    /**
     * 注册服务内鉴权过滤器 {@link AuthVerifyFilter}，拦截所有路径（/*）。
     * order=10 让它尽量早执行：鉴权不通过直接短路返回，不让请求继续走后续过滤器与业务逻辑；
     * 未显式指定 order 的过滤器默认为 Ordered.LOWEST_PRECEDENCE，会在本过滤器之后。
     */
    @Bean
    public FilterRegistrationBean<AuthVerifyFilter> authVerifyFilter(AuthProperties authProperties, JwtUtil jwtUtil) {
        FilterRegistrationBean<AuthVerifyFilter> registration = new FilterRegistrationBean<>();
        registration.setFilter(new AuthVerifyFilter(authProperties, jwtUtil));
        registration.addUrlPatterns("/*");
        registration.setOrder(10);
        registration.setName("authVerifyFilter");
        return registration;
    }

    /**
     * 注册角色拦截器，配合 {@code @RequireRole} 注解实现管理端接口的 ADMIN 角色校验。
     * 用拦截器而非在过滤器里做角色判断：角色规则是按 Controller 方法/类声明的，
     * 只有拿到 HandlerMethod 才能读取注解，这正是拦截器 preHandle 的定位。
     */
    @Bean
    public WebMvcConfigurer roleInterceptorConfigurer() {
        return new WebMvcConfigurer() {
            @Override
            public void addInterceptors(InterceptorRegistry registry) {
                registry.addInterceptor(new RoleInterceptor()).addPathPatterns("/**");
            }
        };
    }
}