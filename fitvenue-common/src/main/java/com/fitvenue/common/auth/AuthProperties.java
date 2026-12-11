package com.fitvenue.common.auth;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.ArrayList;
import java.util.List;

/**
 * 鉴权配置：JWT 密钥、有效期、内部接口令牌、服务内白名单
 */
@Data
@ConfigurationProperties(prefix = "fitvenue.auth")
public class AuthProperties {

    /** JWT 签名密钥（HS256 要求至少 32 字节），生产环境必须更换并通过 Nacos 下发 */
    private String secret = "fitvenue-jwt-secret-please-change-in-production-2026";

    /** token 有效期（小时） */
    private int expireHours = 24;

    /** 内部接口令牌：服务间 Feign 调用必须携带 X-Inner-Token 且与该值一致 */
    private String innerToken = "fitvenue-inner-secret";

    /** 是否启用服务内 JWT 二次校验（网关已校验过一次，此处是纵深防御） */
    private boolean enabled = true;

    /** 服务内免登录白名单（Ant 风格），例如 /api/venue/** */
    private List<String> whitelist = new ArrayList<>();
}