package com.example.jobtracker;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

public record JobSearchCriteria(
        String keywords, String region, String country, String seniority,
        int page, int updatedWithinDays, boolean titleOnly, boolean excludeAiTraining,
        String workArrangement) {

    public JobSearchCriteria(String keywords, String region, String country, String seniority,
            int page, int updatedWithinDays, boolean titleOnly, boolean excludeAiTraining) {
        this(keywords, region, country, seniority, page, updatedWithinDays, titleOnly, excludeAiTraining, "REMOTE");
    }

    public JobSearchCriteria(String keywords, String region, String country, String seniority,
            int page, int updatedWithinDays) {
        this(keywords, region, country, seniority, page, updatedWithinDays, false, false);
    }

    public JobSearchCriteria withPage(int nextPage) {
        return new JobSearchCriteria(keywords, region, country, seniority,
                nextPage, updatedWithinDays, titleOnly, excludeAiTraining, workArrangement);
    }

    private static final Set<String> SENIORITIES = Set.of(
            "Entry-level", "Mid-level", "Senior", "Manager", "Director", "Executive"
    );

    public JobSearchCriteria {
        keywords = keywords == null ? "" : keywords.trim().replaceAll("\\s+", " ");
        region = region == null ? "EUROPE" : region.trim().toUpperCase(Locale.ROOT);
        country = country == null ? "" : country.trim().toUpperCase(Locale.ROOT);
        seniority = seniority == null ? "" : seniority.trim();
        workArrangement = workArrangement == null ? "REMOTE" : workArrangement.trim().toUpperCase(Locale.ROOT);

        Map<String, String> errors = new LinkedHashMap<>();
        if (keywords.length() > 120) errors.put("keywords", "Use 120 characters or fewer.");
        if (!JobLocations.regions().contains(region)) {
            errors.put("region", "Choose a supported region or any location.");
        }
        if (!country.isEmpty() && !JobLocations.supported(country)) {
            errors.put("country", "Choose a supported country.");
        } else if (!country.isEmpty() && !JobLocations.inRegion(country, region)) {
            errors.put("country", "Choose a country in the selected region or switch to any location.");
        }
        if (!Set.of("REMOTE", "NON_REMOTE", "ANY").contains(workArrangement)) {
            errors.put("workArrangement", "Choose remote, on-site / hybrid or all work arrangements.");
        }
        if (!seniority.isEmpty() && !SENIORITIES.contains(seniority)) {
            errors.put("seniority", "Choose a supported experience level.");
        }
        if (page < 1 || page > 500) errors.put("page", "Page must be between 1 and 500.");
        if (!Set.of(0, 7, 14, 30).contains(updatedWithinDays)) {
            errors.put("updatedWithinDays", "Choose any date, 7, 14 or 30 days.");
        }
        if (!errors.isEmpty()) throw new InvalidJobSearchException(errors);
    }
}
