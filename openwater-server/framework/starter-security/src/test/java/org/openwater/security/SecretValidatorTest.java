package org.openwater.security;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * port 自 water-supply-platform water-common SecretValidatorTest 的护栏语义（internal-secret 用例随该机制移除，
 * 校验对象改为 {@link JwtProperties}，直接构造注入、无需 ReflectionTestUtils）。
 * 调用方式：{@code new SecretValidator(props).validate()}（@PostConstruct 所调用的同一实例方法）。
 */
class SecretValidatorTest {

    /** 已泄露到源码/文档的密钥（与 SecretValidator 常量同源），禁止作为生产配置使用。 */
    private static final String PUBLIC_JWT =
            "5d9829bc3fa2aeeea23b7452efde1a0c5525795feeeb079bdbd7b4569936cf72";
    /** 历史公开弱默认值。 */
    private static final String LEGACY_WEAK_JWT =
            "water-platform-secret-key-must-be-at-least-256-bits-long";

    private SecretValidator validator(String secret) {
        JwtProperties props = new JwtProperties();
        props.setSecret(secret);
        return new SecretValidator(props);
    }

    @Test
    void rejectsNullSecret() {
        assertThatThrownBy(validator(null)::validate)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("不能为空");
    }

    @Test
    void rejectsBlankSecret() {
        assertThatThrownBy(validator("   ")::validate)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("不能为空");
    }

    @Test
    void rejectsTooShortSecret() {
        assertThatThrownBy(validator("t".repeat(31))::validate)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("长度不足");
    }

    @Test
    void rejectsLegacyWeakDefaultSecret() {
        assertThatThrownBy(validator(LEGACY_WEAK_JWT)::validate)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("公开");
    }

    @Test
    void rejectsLeakedSecretEvenWhenItIsLongEnough() {
        assertThatThrownBy(validator(PUBLIC_JWT)::validate)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("公开");
    }

    @Test
    void acceptsStrongSecret() {
        String strong = "f39b4c1a92d0e7b8a5c31648290ee77d45bc6fa2817d03eb9a4f2c6518bb0e7d";
        assertThatCode(validator(strong)::validate).doesNotThrowAnyException();
    }
}
