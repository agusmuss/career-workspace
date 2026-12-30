package com.example.jobtracker;

import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.Optional;

@Service
public class JobApplicationService {

    private final JobApplicationRepository jobApplicationRepository;

    public JobApplicationService(
            JobApplicationRepository jobApplicationRepository) {

        this.jobApplicationRepository = jobApplicationRepository;
    }

    @Transactional(readOnly = true)
    public List<JobApplication> findAll() {
        return jobApplicationRepository.findAll();
    }

    @Transactional
public JobApplication create(CreateJobApplicationRequest request) {
    JobApplication application = new JobApplication(
            request.company(),
            request.position(),
            request.status(),
            request.appliedDate(),
            request.notes()
    );

    return jobApplicationRepository.save(application);
}

@Transactional(readOnly = true)
public Optional<JobApplication> findById(Long id) {
    return jobApplicationRepository.findById(id);
}

@Transactional
public Optional<JobApplication> update(
        Long id,
        UpdateJobApplicationRequest request) {

    Optional<JobApplication> found =
            jobApplicationRepository.findById(id);

    if (found.isEmpty()) {
        return Optional.empty();
    }

    JobApplication application = found.get();

    application.updateDetails(
            request.company(),
            request.position(),
            request.status(),
            request.appliedDate(),
            request.notes()
    );

    return Optional.of(jobApplicationRepository.save(application));
}

@Transactional
public boolean delete(Long id) {
    Optional<JobApplication> found =
            jobApplicationRepository.findById(id);

    if (found.isEmpty()) {
        return false;
    }

    jobApplicationRepository.delete(found.get());
    return true;
}

}
