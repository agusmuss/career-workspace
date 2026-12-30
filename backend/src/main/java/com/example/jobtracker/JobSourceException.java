package com.example.jobtracker;

import org.springframework.http.HttpStatus;

public class JobSourceException extends RuntimeException {
    private static final long serialVersionUID = 1L;
    private final HttpStatus status;
    private final int retryAfterSeconds;

    public JobSourceException(HttpStatus status, String message) {
        this(status, message, 0);
    }

    public JobSourceException(HttpStatus status, String message, int retryAfterSeconds) {
        super(message);
        this.status = status;
        this.retryAfterSeconds = retryAfterSeconds;
    }

    public HttpStatus status() {
        return status;
    }

    public int retryAfterSeconds() {
        return retryAfterSeconds;
    }
}
