package com.example.jobtracker;

import java.time.Instant;
import java.util.List;

public record JobSearchResult(
        List<JobPosting> jobs, int page, int scannedCount,
        boolean hasNextPage, Instant fetchedAt, int lastPage, Integer nextPage,
        String searchId, boolean pageReady) {
    public JobSearchResult(List<JobPosting> jobs, int page, int scannedCount,
            boolean hasNextPage, Instant fetchedAt) {
        this(jobs, page, scannedCount, hasNextPage, fetchedAt, page, hasNextPage ? page + 1 : null, null, true);
    }

    public JobSearchResult {
        jobs = List.copyOf(jobs);
    }
}
