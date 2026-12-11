package com.fitvenue.common.feign;

import com.fitvenue.common.auth.AuthProperties;
import feign.RequestInterceptor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Feign 公共配置（经 AutoConfiguration.imports 自动装配）：
 * 向容器注册 {@link FeignCommonInterceptor}，让所有 Feign 客户端自动携带内部令牌与链路信息。
 * {@code @ConditionalOnClass} 保证只有引入了 OpenFeign 依赖的服务才装配——
 * gateway/纯工具场景没有 feign 类，不加载本配置直接跳过，避免类缺失报错。
 */
@Configuration
@ConditionalOnClass(RequestInterceptor.class)
public class FeignCommonConfig {

    /**
     * 注册全局 Feign 拦截器：绑定鉴权配置以获取 inner-token 值。
     * 声明为 RequestInterceptor 接口类型，OpenFeign 会对容器内所有该类型 Bean 生效。
     */
    @Bean
    public RequestInterceptor feignCommonInterceptor(AuthProperties authProperties) {
        return new FeignCommonInterceptor(authProperties);
    }
}