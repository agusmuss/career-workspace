package com.example.jobtracker;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;

import org.springframework.web.util.HtmlUtils;

/** Conservative checks for obvious contradictions in the source's job labels. */
public final class JobRelevanceFilter {
    private static final Map<String, Integer> LEVELS = Map.of(
            "entry level", 0, "mid level", 1, "senior", 2,
            "manager", 3, "director", 4, "executive", 5);
    private static final String AI = "(?:ai|llms?|artificial intelligence|large language models?)";
    private static final String GAP = "(?:\\s+[\\p{L}\\p{N}]+){0,4}\\s+";
    private static final String TRAINING_ROLE =
            "(?:trainers?|tutors?|raters?|annotators?|evaluators?|reviewers?|"
                    + "training(?:\\s+data)?\\s+(?:specialists?|experts?|contributors?|associates?))";
    private static final Pattern AI_TRAINING_ROLE = words(
            AI + GAP + TRAINING_ROLE + "|" + TRAINING_ROLE + GAP + AI
                    + "|(?:train|teach|evaluate|rate|annotate)\\s+" + AI
                    + "|(?:data|text|image|video|audio)\\s+(?:annotators?|labelers?|labellers?)");
    private static final Set<String> TRAINING_CATEGORIES = Set.of(
            "ai training", "ai model training", "llm training", "ai data annotation");

    private static final Pattern EXECUTIVE = words(
            "chief|ceo|cto|cfo|coo|cpo|cmo|cio|ciso|cpto|cro|chro|"
                    + "founder|co founder|vice president|president|vp|svp|evp");
    private static final Pattern DIRECTOR = words("director|head of");
    private static final Pattern MANAGER = words("manager");
    private static final Pattern SENIOR = words(
            "senior|sr|principal|staff(?:\\s+[\\p{L}\\p{N}]+){0,3}\\s+(?:engineer|developer|architect)|"
                    + "lead\\s+(?:software|engineer|developer|architect|frontend|backend|front end|back end|full stack|data|qa|product)|"
                    + "(?:tech|technical|team|engineering)\\s+lead");
    private static final Pattern ENTRY = words("junior|jr|intern|internship|graduate|fresher|trainee|entry level|early career");

    private JobRelevanceFilter() {}

    public static boolean allows(HimalayasClient.Job job, JobSearchCriteria criteria) {
        return allows(job.title(), job.categories(), job.seniority(), criteria);
    }

    public static boolean allows(String title, List<String> categories, List<String> seniority, JobSearchCriteria criteria) {
        return (!criteria.excludeAiTraining() || !isAiTraining(title, categories))
                && matchesSeniority(title, seniority, criteria.seniority());
    }

    static boolean isAiTraining(HimalayasClient.Job job) {
        return isAiTraining(job.title(), job.categories());
    }

    private static boolean isAiTraining(String title, List<String> categories) {
        if (AI_TRAINING_ROLE.matcher(normalize(title)).find()) return true;
        return values(categories).stream().map(JobRelevanceFilter::normalize)
                .anyMatch(category -> TRAINING_CATEGORIES.contains(category)
                        || AI_TRAINING_ROLE.matcher(category).find());
    }

    private static boolean matchesSeniority(String title, List<String> seniority, String selected) {
        if (selected.isBlank()) return true;
        String selectedLevel = normalize(selected);
        List<String> levels = values(seniority).stream().map(JobRelevanceFilter::normalize).toList();
        if (!levels.contains(selectedLevel)) return false;

        int selectedRank = LEVELS.getOrDefault(selectedLevel, -1);
        int highestSourceRank = levels.stream().mapToInt(level -> LEVELS.getOrDefault(level, -1))
                .max().orElse(-1);
        return highestSourceRank <= selectedRank && titleRank(title) <= selectedRank;
    }

    static List<String> arbeitnowSeniority(String title, List<String> jobTypes) {
        String text = normalize(title + " " + String.join(" ", values(jobTypes)));
        int rank = Math.max(titleRank(title), values(jobTypes).stream().mapToInt(JobRelevanceFilter::titleRank).max().orElse(-1));
        if (rank == 5 || words("executive|geschäftsleitung").matcher(text).find()) return List.of("Executive");
        if (rank == 4) return List.of("Director");
        if (rank == 3 || words("teamleitung|senior manager").matcher(text).find()) return List.of("Manager");
        if (rank == 2 || words("mid senior").matcher(text).find()) return List.of("Senior");
        if (words("mid|berufserfahren|experienced|expérimenté").matcher(text).find()) return List.of("Mid-level");
        if (rank == 0 || words("entry|berufseinstieg|berufseinsteiger|werkstudent|praktikum|praktikumsvertrag|"
                + "working student|apprenticeship|débutant|stage|student college|no experience required|geen ervaring vereist")
                .matcher(text).find()) return List.of("Entry-level");
        return List.of();
    }

    private static int titleRank(String title) {
        String text = normalize(title);
        if (EXECUTIVE.matcher(text).find()) return 5;
        if (DIRECTOR.matcher(text).find()) return 4;
        if (SENIOR.matcher(text).find()) return MANAGER.matcher(text).find() ? 3 : 2;
        // A Junior Project Manager can genuinely be an entry-level role.
        if (ENTRY.matcher(text).find()) return 0;
        if (MANAGER.matcher(text).find()) return 3;
        return -1;
    }

    private static Pattern words(String expression) {
        return Pattern.compile("(?<![\\p{L}\\p{N}])(?:" + expression + ")(?![\\p{L}\\p{N}])");
    }

    private static String normalize(String value) {
        return HtmlUtils.htmlUnescape(Objects.toString(value, "").replaceAll("<[^>]*>", " "))
                .toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]+", " ").trim();
    }

    private static List<String> values(List<String> values) {
        return values == null ? List.of() : values.stream().filter(Objects::nonNull).toList();
    }
}
