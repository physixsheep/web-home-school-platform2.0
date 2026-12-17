package com.homeschool.platform.common.validation;

import com.homeschool.platform.common.exception.BusinessException;

import java.util.regex.Pattern;

public final class PasswordPolicy {

    public static final String DESCRIPTION =
            "密码长度须为 8 到 72 位，且同时包含大写字母、小写字母和数字";
    public static final String REGEX = "^(?=.*[a-z])(?=.*[A-Z])(?=.*\\d).{8,72}$";
    private static final Pattern PATTERN = Pattern.compile(REGEX);

    private PasswordPolicy() {
    }

    public static void validate(String password) {
        if (password == null || !PATTERN.matcher(password).matches()) {
            throw new BusinessException(DESCRIPTION);
        }
    }
}
