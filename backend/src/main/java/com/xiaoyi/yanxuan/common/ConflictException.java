package com.xiaoyi.yanxuan.common;

/** A 409 response that carries the current server state or per-entry differences. */
public class ConflictException extends RuntimeException {
    private final Object data;

    public ConflictException(String message, Object data) {
        super(message);
        this.data = data;
    }

    public Object getData() {
        return data;
    }
}
