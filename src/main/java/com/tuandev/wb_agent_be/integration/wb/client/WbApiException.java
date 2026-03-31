package com.tuandev.wb_agent_be.integration.wb.client;

public class WbApiException extends RuntimeException {

    private final int statusCode;
    private final Long retryAfterSeconds;

    public WbApiException(String message, int statusCode) {
        this(message, statusCode, null);
    }

    public WbApiException(String message, int statusCode, Long retryAfterSeconds) {
        super(message);
        this.statusCode = statusCode;
        this.retryAfterSeconds = retryAfterSeconds;
    }

    public int getStatusCode() {
        return statusCode;
    }

    public Long getRetryAfterSeconds() {
        return retryAfterSeconds;
    }

    public boolean isRetryable() {
        return statusCode == 429 || statusCode >= 500;
    }
}
