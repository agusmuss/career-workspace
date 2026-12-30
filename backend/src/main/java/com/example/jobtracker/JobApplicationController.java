package com.example.jobtracker;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
@RestController
@RequestMapping("/api/applications")
public class JobApplicationController {

    private final JobApplicationService jobApplicationService;

    public JobApplicationController(
            JobApplicationService jobApplicationService) {

        this.jobApplicationService = jobApplicationService;
    }

    @GetMapping
    public List<JobApplication> getApplications() {
        return jobApplicationService.findAll();
    }

    @PostMapping
@ResponseStatus(HttpStatus.CREATED)
public JobApplication createApplication(
        @Valid @RequestBody CreateJobApplicationRequest request) {

    return jobApplicationService.create(request);
}

@GetMapping("/{id}")
public ResponseEntity<JobApplication> getApplication(
        @PathVariable("id") Long id) {

    JobApplication application = jobApplicationService.findById(id)
            .orElseThrow(JobApplicationNotFoundException::new);
    return ResponseEntity.ok(application);
}
 @PutMapping("/{id}")
public ResponseEntity<JobApplication> updateApplication(
        @PathVariable("id") Long id,
        @Valid @RequestBody UpdateJobApplicationRequest request) {

    JobApplication application = jobApplicationService.update(id, request)
            .orElseThrow(JobApplicationNotFoundException::new);
    return ResponseEntity.ok(application);
}

@DeleteMapping("/{id}")
public ResponseEntity<Void> deleteApplication(
        @PathVariable("id") Long id) {

    boolean deleted = jobApplicationService.delete(id);

    if (deleted) {
        return ResponseEntity.noContent().build();
    }

    throw new JobApplicationNotFoundException();
}

}
