package com.water.supply.security;

import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SecretValidatorTest {

    private static final String PUBLIC_JWT =
            "5d9829bc3fa2aeeea23b7452efde1a0c5525795feeeb079bdbd7b4569936cf72";
    private static final String PUBLIC_INTERNAL =
            "705a88a81cc9172b7292cf587458622213795d4bd596191ce499a82b3e0316d4";

    @Test
    void rejectsLeakedJwtSecretEvenWhenItIsLongEnough() {
        SecretValidator validator = validator(PUBLIC_JWT, "a-valid-internal-secret-with-32-bytes!");

        assertThatThrownBy(validator::validate)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("公开");
    }

    @Test
    void rejectsLeakedInternalSecretEvenWhenItIsLongEnough() {
        SecretValidator validator = validator("a-valid-jwt-secret-with-32-bytes-long!", PUBLIC_INTERNAL);

        assertThatThrownBy(validator::validate)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("公开");
    }

    @Test
    void rejectsBlankSecrets() {
        SecretValidator validator = validator(" ", "");

        assertThatThrownBy(validator::validate)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("不能为空");
    }

    private SecretValidator validator(String jwtSecret, String internalSecret) {
        SecretValidator validator = new SecretValidator();
        ReflectionTestUtils.setField(validator, "jwtSecret", jwtSecret);
        ReflectionTestUtils.setField(validator, "internalSecret", internalSecret);
        return validator;
    }
}
