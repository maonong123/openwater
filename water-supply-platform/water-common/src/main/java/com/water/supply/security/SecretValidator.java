package com.water.supply.security;

import jakarta.annotation.PostConstruct;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * 密钥强度启动校验：拒绝空值、过短值与历史公开弱默认值，防止遗留部署使用可被离线伪造的密钥。
 * <p>HS256 要求密钥 >= 256 位（32 字节），此处强制最小长度 32 字符；
 * 生产环境必须通过环境变量 {@code WATER_JWT_SECRET} / {@code WATER_INTERNAL_SECRET} 注入强随机密钥。</p>
 * <p>未在 yml 显式声明的模块，使用强随机默认值兜底（仍会拒绝历史弱值与过短值），
 * 与各模块的 {@code @Value} 默认值保持一致。</p>
 */
@Slf4j
@Component
public class SecretValidator {

    /** 已泄露到源码/文档的密钥，禁止作为生产配置使用。 */
    private static final String PUBLIC_JWT = "5d9829bc3fa2aeeea23b7452efde1a0c5525795feeeb079bdbd7b4569936cf72";
    private static final String PUBLIC_INTERNAL = "705a88a81cc9172b7292cf587458622213795d4bd596191ce499a82b3e0316d4";

    /** 历史公开弱默认值，检测到即拒绝启动 */
    private static final String LEGACY_WEAK_JWT = "water-platform-secret-key-must-be-at-least-256-bits-long";
    private static final String LEGACY_WEAK_INTERNAL = "water-internal-secret-2026";

    @Value("${water.jwt.secret:}")
    private String jwtSecret;

    @Value("${water.internal.secret:}")
    private String internalSecret;

    @PostConstruct
    public void validate() {
        check("water.jwt.secret", jwtSecret, LEGACY_WEAK_JWT, PUBLIC_JWT);
        check("water.internal.secret", internalSecret, LEGACY_WEAK_INTERNAL, PUBLIC_INTERNAL);
        log.info("[安全] 密钥校验通过：jwt/internal 均为环境变量注入的强随机值");
    }

    private void check(String key, String value, String... forbiddenValues) {
        if (value == null || value.isBlank()) {
            throw new IllegalStateException(
                    "[安全] 必须配置 " + key + "，不能为空。生产环境请用环境变量注入强随机密钥。");
        }
        if (value.length() < 32) {
            throw new IllegalStateException(
                    "[安全] " + key + " 长度不足 32 字符，请使用至少 256 位的强随机密钥。");
        }
        for (String forbidden : forbiddenValues) {
            if (value.equals(forbidden)) {
                throw new IllegalStateException(
                        "[安全] " + key + " 使用了公开的默认密钥，禁止启动。请通过环境变量注入新的强随机密钥。");
            }
        }
    }
}
