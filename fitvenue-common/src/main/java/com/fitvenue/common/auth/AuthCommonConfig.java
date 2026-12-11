package com.fitvenue.common.auth;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import jakarta.annotation.PostConstruct;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 鉴权公共配置（经 AutoConfiguration.imports 自动装配，网关与各业务服务共享）：
 * 启用 {@link AuthProperties} 配置绑定（fitvenue.auth.*）并向容器注册 {@link JwtUtil}。
 */
@Slf4j
@Configuration
@EnableConfigurationProperties(AuthProperties.class)
public class AuthCommonConfig {

    /**
     * 安全护栏：检测到仓库内置默认密钥/令牌时显著告警。
     * 演示环境允许（保证本地可直接启动）；生产环境必须通过 Nacos 覆盖为高强度随机密钥。
     */
    @PostConstruct
    public void warnOnDefaultSecret() {
        String secret = authProperties.getSecret();
        if (secret == null || secret.isBlank()) {
            log.warn("JWT 密钥未配置，签发/验签将失败");
        } else {
            if (secret.getBytes(java.nio.charset.StandardCharsets.UTF_8).length < 32) {
                log.warn("JWT 密钥字节长度不足 32 字节（HS256 最低要求）");
            }
            if (secret.startsWith("fitvenue-jwt-secret")) {
                log.warn("====================================================================");
                log.warn("!! 当前使用默认 JWT 密钥——仅供本地演示，生产环境必须更换 !!");
                log.warn("====================================================================");
            }
        }
        String innerToken = authProperties.getInnerToken();
        if (innerToken == null || innerToken.isBlank() || innerToken.startsWith("fitvenue-inner-token")) {
            log.warn("!! 当前使用默认或空内部服务令牌——生产环境必须通过配置中心覆盖 !!");
        }
    }

    /**
     * JWT 工具单例：绑定鉴权配置（密钥/有效期），网关与各服务用同一密钥才能互相校验 token。
     * 放在 common 里统一注册，避免每个服务重复声明造成密钥来源不一致。
     */
    private final AuthProperties authProperties;

    public AuthCommonConfig(AuthProperties authProperties) {
        this.authProperties = authProperties;
    }

    @Bean
    public JwtUtil jwtUtil(AuthProperties authProperties) {
        return new JwtUtil(authProperties);
    }
}