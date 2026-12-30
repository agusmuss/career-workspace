package com.example.jobtracker;

import java.util.Map;

public class InvalidJobSearchException extends RuntimeException {
    private static final long serialVersionUID = 1L;
    private final Map<String, String> fieldErrors;

    public InvalidJobSearchException(Map<String, String> fieldErrors) {
        super("Please check the search filters.");
        this.fieldErrors = Map.copyOf(fieldErrors);
    }

    public Map<String, String> fieldErrors() {
        return fieldErrors;
    }
}
