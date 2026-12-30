package com.example.jobtracker;

import java.time.Instant;
import java.util.List;

public record JobPosting(
        String id, String title, String company, String excerpt, String employmentType,
        List<String> seniority, List<String> countries, List<Double> timezones,
        Instant sourceUpdatedAt, Instant expiresAt, String url,
        String source, String sourceUrl, String workArrangement, String location) {

    public JobPosting(String id, String title, String company, String excerpt, String employmentType,
            List<String> seniority, List<String> countries, List<Double> timezones,
            Instant sourceUpdatedAt, Instant expiresAt, String url) {
        this(id, title, company, excerpt, employmentType, seniority, countries, timezones,
                sourceUpdatedAt, expiresAt, url, "Himalayas", "https://himalayas.app", "REMOTE", "");
    }

    public JobPosting {
        seniority = List.copyOf(seniority);
        countries = List.copyOf(countries);
        timezones = List.copyOf(timezones);
    }
}
