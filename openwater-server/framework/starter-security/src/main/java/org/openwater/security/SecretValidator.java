package org.openwater.security;

import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/**
 * 密钥强度启动校验（port 自 water-supply-platform water-common SecretValidator）：
 * 拒绝空值、过短值与历史公开弱默认值，防止遗留部署使用可被离线伪造的密钥。
 * <p>HS256 要求密钥 >= 256 位（32 字节），此处强制最小长度 32 字符；
 * 密钥必须通过环境变量 {@code WATER_JWT_SECRET} 注入强随机值。</p>
 * <p>旧版对内部密钥 {@code water.internal.secret} 的校验分支随内部接口密钥机制一并移除
 * （OpenWater 无内部密钥）；强度规则逐条保留，配置前缀同步改为 {@code openwater.jwt.secret}。</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class SecretValidator {

    /** 已泄露到源码/文档的密钥，禁止作为生产配置使用。 */
    private static final String PUBLIC_JWT = "5d9829bc3fa2aeeea23b7452efde1a0c5525795feeeb079bdbd7b4569936cf72";

    /** 历史公开弱默认值，检测到即拒绝启动 */
    private static final String LEGACY_WEAK_JWT = "water-platform-secret-key-must-be-at-least-256-bits-long";

    private final JwtProperties jwtProperties;

    @PostConstruct
    public void validate() {
        check("openwater.jwt.secret", jwtProperties.getSecret(), PUBLIC_JWT, LEGACY_WEAK_JWT);
        log.info("[安全] 密钥校验通过：jwt secret 为环境变量注入的强随机值");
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
