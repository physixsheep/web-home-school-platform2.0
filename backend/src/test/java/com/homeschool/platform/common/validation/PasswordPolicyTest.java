package com.homeschool.platform.common.validation;

import com.homeschool.platform.common.exception.BusinessException;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PasswordPolicyTest {

    @Test
    void acceptsStrongPassword() {
        assertThatCode(() -> PasswordPolicy.validate("StrongPass1"))
                .doesNotThrowAnyException();
    }

    @Test
    void rejectsWeakPassword() {
        assertThatThrownBy(() -> PasswordPolicy.validate("weakpassword"))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("大写字母");
    }
}
