package org.openwater.security;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
@Validated
@ConfigurationProperties(prefix = "openwater.jwt")
public class JwtProperties {
    /** HS256 密钥，>=32 chars，来源环境变量 WATER_JWT_SECRET，必填 */
    @NotBlank
    private String secret;
    private String issuer = "openwater";
    /** 单 token 有效期（旧系统 30 天，port 保真；改短属未来版本决策） */
    private long expireDays = 30;
}
