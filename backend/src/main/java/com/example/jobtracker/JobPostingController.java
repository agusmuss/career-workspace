package com.example.jobtracker;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/jobs")
public class JobPostingController {
    private final JobSearchService jobSearchService;

    public JobPostingController(JobSearchService jobSearchService) {
        this.jobSearchService = jobSearchService;
    }

    @GetMapping
    public JobSearchResult search(
            @RequestParam(name = "keywords", defaultValue = "") String keywords,
            @RequestParam(name = "region", defaultValue = "EUROPE") String region,
            @RequestParam(name = "country", defaultValue = "") String country,
            @RequestParam(name = "seniority", defaultValue = "") String seniority,
            @RequestParam(name = "page", defaultValue = "1") int page,
            @RequestParam(name = "updatedWithinDays", defaultValue = "0") int updatedWithinDays,
            @RequestParam(name = "titleOnly", defaultValue = "false") boolean titleOnly,
            @RequestParam(name = "excludeAiTraining", defaultValue = "false") boolean excludeAiTraining,
            @RequestParam(name = "workArrangement", defaultValue = "REMOTE") String workArrangement,
            @RequestParam(name = "searchId", defaultValue = "") String searchId) {
        JobSearchCriteria criteria = new JobSearchCriteria(
                keywords, region, country, seniority, page, updatedWithinDays, titleOnly, excludeAiTraining, workArrangement);
        return searchId.isBlank() ? jobSearchService.search(criteria) : jobSearchService.search(criteria, searchId);
    }

    @GetMapping("/countries")
    public List<JobLocations.CountryOption> countries() {
        return JobLocations.countries();
    }
}
