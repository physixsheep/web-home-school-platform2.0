package com.homeschool.platform.common.api;

public final class ApiErrorCodes {

    public static final int VALIDATION_FAILED = 1001;
    public static final int UNAUTHORIZED = 1002;
    public static final int FORBIDDEN = 1003;
    public static final int NOT_FOUND = 1004;
    public static final int TOO_MANY_REQUESTS = 1005;
    public static final int ACCOUNT_LOCKED = 2002;
    public static final int CONFLICT = 3002;
    public static final int INTERNAL_ERROR = 5001;

    private ApiErrorCodes() {
    }

    public static int fromHttpStatus(int status) {
        return switch (status) {
            case 400 -> VALIDATION_FAILED;
            case 401 -> UNAUTHORIZED;
            case 403 -> FORBIDDEN;
            case 404 -> NOT_FOUND;
            case 409 -> CONFLICT;
            case 423 -> ACCOUNT_LOCKED;
            case 429 -> TOO_MANY_REQUESTS;
            default -> status >= 500 ? INTERNAL_ERROR : VALIDATION_FAILED;
        };
    }
}
