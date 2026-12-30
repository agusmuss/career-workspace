package com.example.jobtracker;

public class JobApplicationNotFoundException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public JobApplicationNotFoundException() {
        super("Application not found.");
    }
}
