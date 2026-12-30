package com.example.jobtracker;

public class JobSearchExpiredException extends RuntimeException {
    private static final long serialVersionUID = 1L;

    public JobSearchExpiredException() {
        super("This search has expired. Run the search again to refresh the results.");
    }
}
