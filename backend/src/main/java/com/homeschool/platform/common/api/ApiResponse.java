package com.homeschool.platform.common.api;

public record ApiResponse<T>(int code, String message, T data, long timestamp) {

    public static <T> ApiResponse<T> success(T data) {
        return new ApiResponse<>(0, "操作成功", data, System.currentTimeMillis());
    }

    public static ApiResponse<Void> success() {
        return new ApiResponse<>(0, "操作成功", null, System.currentTimeMillis());
    }

    public static <T> ApiResponse<T> failure(int code, String message) {
        return new ApiResponse<>(code, message, null, System.currentTimeMillis());
    }
}

