package com.example.jobtracker;

import java.util.List;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class JobRelevanceFilterTest {
    @Test
    void hidesExplicitTrainingRolesEvenWhenSourceSaysEntryLevel() {
        for (String title : List.of("Coding Expert, AI Trainer", "LLM Evaluator", "AI Coding Agent Trainer",
                "AI Tutor", "Data Annotator", "Trainer for AI Models", "AI Training Data Specialist")) {
            assertFalse(JobRelevanceFilter.allows(job(title, List.of("Entry-level"), List.of()),
                    criteria("Entry-level", true)), title);
        }
    }

    @Test
    void recognizesTrainingCategoriesEvenWithAGenericTitle() {
        assertFalse(JobRelevanceFilter.allows(job("Coding Expert", List.of("Entry-level"),
                List.of("Software-Engineer", "AI-Coding-Agent-Trainer")), criteria("Entry-level", true)));
    }

    @Test
    void trainingRolesAreMatchedWithHtmlAndPunctuationNormalized() {
        assertFalse(JobRelevanceFilter.allows(job("Coding Expert, <b>AI</b>—Trainer", List.of("Entry-level"), List.of()),
                criteria("Entry-level", true)));
    }

    @Test
    void normalAiEngineeringAndModelTrainingDescriptionsArePreserved() {
        for (String title : List.of("Junior AI/ML Engineer", "AI Training Infrastructure Engineer",
                "Junior Product Engineer TS, React, Next.js & AI", "Machine Learning Engineer")) {
            // The fixture description contains training/evaluation language used in normal engineering too.
            assertTrue(JobRelevanceFilter.allows(job(title, List.of("Entry-level"),
                    List.of("AI-Engineer", "Machine-Learning-Engineer")), criteria("Entry-level", true)), title);
        }
    }

    @Test
    void disablingTheTrainingOptionAllowsTrainingRoles() {
        assertTrue(JobRelevanceFilter.allows(job("AI Trainer", List.of("Entry-level"), List.of("AI-Trainer")),
                criteria("Entry-level", false)));
    }

    @Test
    void rejectsTheRealCtoLabelConflictFromJuniorSearches() {
        HimalayasClient.Job cto = job("Chief Technology Officer (CTO)",
                List.of("Mid-level", "Entry-level", "Executive"), List.of("CTO"));
        assertFalse(JobRelevanceFilter.allows(cto, criteria("Entry-level", true)));
        assertTrue(JobRelevanceFilter.allows(cto, criteria("Executive", true)));
    }

    @Test
    void rejectsObviousSeniorTitlesEvenWhenOnlyTaggedEntryLevel() {
        for (String title : List.of("Senior TypeScript Developer", "Sr. Java Developer", "Lead Frontend Developer",
                "Staff Software Engineer", "Principal Engineer", "Head of Engineering", "Engineering Manager",
                "Director of Engineering", "Chief Technology Officer (CTO)", "Technical Lead")) {
            assertFalse(JobRelevanceFilter.allows(job(title, List.of("Entry-level"), List.of()),
                    criteria("Entry-level", false)), title);
        }
    }

    @Test
    void rejectsHigherSourceLabelsEvenWithAnAmbiguousTitle() {
        HimalayasClient.Job job = job("Software Engineer", List.of("Entry-level", "Senior"), List.of());
        assertFalse(JobRelevanceFilter.allows(job, criteria("Entry-level", false)));
        assertTrue(JobRelevanceFilter.allows(job, criteria("Senior", false)));
    }

    @Test
    void acceptsGenuineJuniorAndGraduateRoles() {
        for (String title : List.of("Junior TypeScript Developer", "Graduate Software Engineer",
                "Junior Project Manager", "Lead Generation Specialist", "Frontend Intern")) {
            assertTrue(JobRelevanceFilter.allows(job(title, List.of("Entry-level"), List.of()),
                    criteria("Entry-level", true)), title);
        }
    }

    @Test
    void anyExperienceAllowsSeniorRolesAndMissingLabels() {
        assertTrue(JobRelevanceFilter.allows(job("CTO", List.of("Entry-level", "Executive"), List.of()),
                criteria("", true)));
        assertTrue(JobRelevanceFilter.allows(job("Developer", null, null), criteria("", false)));
    }

    private JobSearchCriteria criteria(String level, boolean hideTraining) {
        return new JobSearchCriteria("", "EUROPE", "", level, 1, 0, false, hideTraining);
    }

    private HimalayasClient.Job job(String title, List<String> levels, List<String> categories) {
        return new HimalayasClient.Job(title, "", "Example", "example", "Full Time", levels,
                List.of(), List.of(), categories, "Train AI models and evaluate AI agents using TypeScript.",
                1800000000L, 1900000000L, "https://himalayas.app/companies/example/jobs/example?utm_source=api",
                "https://himalayas.app/companies/example/jobs/example");
    }
}
