package com.example.jobtracker;

import java.util.Map;

public record ApiError(
        int status,
        String message,
        String path,
        Map<String, String> fieldErrors) {

    public ApiError {
        fieldErrors = Map.copyOf(fieldErrors);
    }
}
