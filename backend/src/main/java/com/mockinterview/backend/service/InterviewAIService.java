package com.mockinterview.backend.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.mockinterview.backend.dto.InterviewRequest;
import com.mockinterview.backend.entity.Answer;
import com.mockinterview.backend.entity.Interview;
import com.mockinterview.backend.entity.Question;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

@Service
public class InterviewAIService {

    private static final Logger log = LoggerFactory.getLogger(InterviewAIService.class);
    private static final long FAILURE_COOLDOWN_MS = 60_000L;
    private final ObjectMapper objectMapper = new ObjectMapper();

    @Autowired(required = false)
    private ChatClient.Builder chatClientBuilder;

    @Value("${spring.ai.openai.api-key:your-openai-api-key}")
    private String apiKey;

    @Value("${ai.timeout.seconds:10}")
    private long aiTimeoutSeconds;

    private volatile long aiCooldownUntilMs = 0L;

    public boolean isAIEnabled() {
        return chatClientBuilder != null
                && apiKey != null
                && !apiKey.isBlank()
                && !apiKey.equals("your-openai-api-key")
                && !apiKey.equals("your-openai-api-key-here")
                && !apiKey.equals("your-production-openai-api-key");
    }

    private boolean canCallLiveAI() {
        return isAIEnabled() && System.currentTimeMillis() >= aiCooldownUntilMs;
    }

    private <T> T callWithTimeout(Supplier<T> task) throws Exception {
        CompletableFuture<T> future = CompletableFuture.supplyAsync(task);
        try {
            return future.get(Math.max(2L, aiTimeoutSeconds), TimeUnit.SECONDS);
        } catch (Exception e) {
            future.cancel(true);
            aiCooldownUntilMs = System.currentTimeMillis() + FAILURE_COOLDOWN_MS;
            throw e;
        }
    }

    public List<Question> generateQuestions(InterviewRequest request, ResumeAnalyzerService.ProfileAnalysis analysis) {
        int count = clampCount(request.getNumberOfQuestions());
        String role = defaultIfBlank(request.getTargetRole(), "Software Engineer");
        String type = defaultIfBlank(request.getInterviewType(), "Technical + HR");
        String difficulty = defaultIfBlank(request.getDifficulty(), "Progressive");
        String level = defaultIfBlank(request.getExperienceLevel(), "Mid-Level");
        String company = defaultIfBlank(request.getTargetCompany(), "");

        if (canCallLiveAI()) {
            try {
                List<Question> aiQuestions = callWithTimeout(() -> {
                    try {
                        return generateQuestionsWithAI(request, analysis, count, role, type, difficulty, level, company);
                    } catch (Exception ex) {
                        throw new RuntimeException(ex);
                    }
                });
                if (aiQuestions.size() >= count) {
                    return aiQuestions.subList(0, count);
                }
                List<Question> fallback = generateTailoredFallbackQuestions(role, company, level, type, difficulty, count, analysis);
                for (int i = aiQuestions.size(); i < count; i++) {
                    Question extra = fallback.get(i);
                    extra.setQuestionNumber(i + 1);
                    aiQuestions.add(extra);
                }
                return aiQuestions;
            } catch (Exception e) {
                log.warn("AI question generation fell back to fast local generator ({})", e.getMessage());
            }
        }

        return generateTailoredFallbackQuestions(role, company, level, type, difficulty, count, analysis);
    }

    private List<Question> generateQuestionsWithAI(
            InterviewRequest request,
            ResumeAnalyzerService.ProfileAnalysis analysis,
            int count,
            String role,
            String type,
            String difficulty,
            String level,
            String company
    ) throws Exception {
        ChatClient chatClient = chatClientBuilder.build();
        String resumeSnippet = analysis.resumeSummary().isBlank() ? "None" : analysis.resumeSummary();
        String jdSnippet = request.getJobDescription() == null || request.getJobDescription().isBlank()
                ? "None"
                : request.getJobDescription().substring(0, Math.min(800, request.getJobDescription().length()));

        String difficultyRule = difficulty.equalsIgnoreCase("Progressive")
                ? "order questions progressively from Easy to Medium to Hard"
                : difficulty + " difficulty";
        String typeRule = isTechnicalAndHrType(type)
                ? "Technical + HR mix (~65% technical/resume/system-design and ~35% HR/behavioral)"
                : type;

        String prompt = """
                Generate %d concise %s-level %s interview questions (%s) for a %s%s.
                Resume: %s | Matched: %s | Gaps: %s | JD: %s
                Return ONLY a JSON array of %d objects with keys:
                questionText, category, difficulty ("Easy"|"Medium"|"Hard"), focusSource ("Resume Deep-Dive"|"JD Skill Gap"|"Core Role"|"HR / Behavioral"), targetSkills (array of 2 strings), hint (1 sentence), sampleAnswer (3-4 sentence strong model answer with concrete example/STAR/metrics), expectedPoints (array of 3 short strings).
                """.formatted(
                count,
                level,
                typeRule,
                difficultyRule,
                role,
                company.isBlank() ? "" : " at " + company,
                resumeSnippet,
                String.join(", ", analysis.matchedSkills()),
                String.join(", ", analysis.gapSkills()),
                jdSnippet,
                count
        );

        String raw = chatClient.prompt().user(prompt).call().content();
        String jsonArray = extractJsonBlock(raw, '[', ']');
        List<Map<String, Object>> parsed = objectMapper.readValue(jsonArray, new TypeReference<>() {});
        List<String> plannedDiffs = buildDifficultyPlan(difficulty, count);

        List<Question> questions = new ArrayList<>();
        int index = 0;
        for (Map<String, Object> item : parsed) {
            String text = stringVal(item.get("questionText"), "");
            if (text.isBlank()) {
                continue;
            }
            String fallbackDiff = index < plannedDiffs.size() ? plannedDiffs.get(index) : "Medium";
            Question q = new Question();
            q.setQuestionNumber(index + 1);
            q.setQuestionText(text);
            q.setCategory(stringVal(item.get("category"), type));
            q.setDifficulty(normalizeDifficulty(stringVal(item.get("difficulty"), fallbackDiff), fallbackDiff));
            q.setFocusSource(stringVal(item.get("focusSource"), "Core Role"));
            q.setTargetSkills(stringListVal(item.get("targetSkills")));
            q.setHint(stringVal(item.get("hint"), "Structure your answer with concrete examples and tradeoffs."));
            q.setSampleAnswer(stringVal(item.get("sampleAnswer"), buildDefaultSampleAnswer(q.getCategory(), q.getTargetSkills(), role)));
            q.setExpectedPoints(stringListVal(item.get("expectedPoints")));
            q.setAnswered(false);
            questions.add(q);
            index++;
        }
        return questions;
    }

    public AnswerEvaluation evaluateAnswer(Question question, Interview interview, String answerText, int timeSpentSeconds) {
        String qText = question != null ? question.getQuestionText() : "Describe your technical experience.";
        if (canCallLiveAI()) {
            try {
                return callWithTimeout(() -> {
                    try {
                        return evaluateAnswerWithAI(qText, question, interview, answerText, timeSpentSeconds);
                    } catch (Exception ex) {
                        throw new RuntimeException(ex);
                    }
                });
            } catch (Exception e) {
                log.warn("AI answer evaluation fell back to Smart Rubric ({})", e.getMessage());
            }
        }
        return evaluateAnswerLocally(question, interview, answerText, timeSpentSeconds);
    }

    private AnswerEvaluation evaluateAnswerWithAI(
            String qText,
            Question question,
            Interview interview,
            String answerText,
            int timeSpentSeconds
    ) throws Exception {
        ChatClient chatClient = chatClientBuilder.build();
        String targetSkills = question != null && question.getTargetSkills() != null
                ? String.join(", ", question.getTargetSkills())
                : "";
        String expectedPoints = question != null && question.getExpectedPoints() != null
                ? String.join("; ", question.getExpectedPoints())
                : "";
        String role = interview != null ? defaultIfBlank(interview.getTargetRole(), "Software Engineer") : "Software Engineer";

        String prompt = """
                Evaluate this %s interview answer.
                Q: %s
                Skills: %s | Expected: %s | Time: %ds
                A: %s
                Return ONLY a JSON object with keys: score, technicalScore, communicationScore, relevanceScore (ints 0-100), feedback, assessment, matchedKeywords (array), missedKeywords (array).
                """.formatted(role, qText, targetSkills, expectedPoints, timeSpentSeconds, answerText);

        String raw = chatClient.prompt().user(prompt).call().content();
        String jsonObj = extractJsonBlock(raw, '{', '}');
        Map<String, Object> parsed = objectMapper.readValue(jsonObj, new TypeReference<>() {});

        int score = clampScore(intVal(parsed.get("score"), 75));
        int tech = clampScore(intVal(parsed.get("technicalScore"), score));
        int comm = clampScore(intVal(parsed.get("communicationScore"), score));
        int rel = clampScore(intVal(parsed.get("relevanceScore"), score));
        String feedback = stringVal(parsed.get("feedback"), "Solid response with clear direction.");
        String assessment = stringVal(parsed.get("assessment"), "Consider adding measurable outcomes and tradeoffs.");
        List<String> matched = stringListVal(parsed.get("matchedKeywords"));
        List<String> missed = stringListVal(parsed.get("missedKeywords"));

        return new AnswerEvaluation(score, tech, comm, rel, feedback, assessment, matched, missed);
    }

    private AnswerEvaluation evaluateAnswerLocally(Question question, Interview interview, String answerText, int timeSpentSeconds) {
        String clean = answerText == null ? "" : answerText.trim();
        String lower = clean.toLowerCase(Locale.ROOT);
        String[] words = clean.isEmpty() ? new String[0] : clean.split("\\s+");
        int wordCount = words.length;

        int depthScore = Math.min(82, 32 + (wordCount * 45) / 85);
        List<String> impactSignals = List.of(
                "because", "tradeoff", "latency", "throughput", "scalable", "cache", "index",
                "test", "metric", "reduced", "improved", "%", "ms", "architecture", "monitor",
                "security", "edge case", "async", "rollback", "complexity"
        );
        int signalHits = 0;
        for (String sig : impactSignals) {
            if (lower.contains(sig)) {
                signalHits++;
            }
        }
        int technicalScore = clampScore(depthScore + Math.min(18, signalHits * 4));

        int sentenceCount = Math.max(1, clean.split("[.!?]+").length);
        int commBase = wordCount >= 35 ? 65 : 42 + wordCount / 2;
        List<String> starSignals = List.of(
                "situation", "task", "action", "result", "first", "then", "finally",
                "learned", "impact", "collaborat", "stakeholder", "example", "specifically"
        );
        int starHits = 0;
        for (String sig : starSignals) {
            if (lower.contains(sig)) {
                starHits++;
            }
        }
        int communicationScore = clampScore(commBase + Math.min(15, sentenceCount * 3) + Math.min(18, starHits * 4));

        List<String> targets = new ArrayList<>();
        if (question != null) {
            if (question.getTargetSkills() != null) {
                targets.addAll(question.getTargetSkills());
            }
            if (question.getExpectedPoints() != null) {
                targets.addAll(question.getExpectedPoints());
            }
        }
        List<String> matchedKeywords = new ArrayList<>();
        List<String> missedKeywords = new ArrayList<>();
        for (String target : targets) {
            String tLower = target.toLowerCase(Locale.ROOT);
            boolean hit = lower.contains(tLower);
            if (!hit) {
                for (String token : tLower.split("[\\s,/]+")) {
                    if (token.length() >= 4 && lower.contains(token)) {
                        hit = true;
                        break;
                    }
                }
            }
            if (hit) {
                matchedKeywords.add(target);
            } else {
                missedKeywords.add(target);
            }
        }

        int relevanceScore;
        if (targets.isEmpty()) {
            relevanceScore = clampScore((technicalScore + communicationScore) / 2);
        } else {
            double ratio = (double) matchedKeywords.size() / targets.size();
            relevanceScore = clampScore((int) Math.round(45 + ratio * 50));
        }

        int overall = clampScore((int) Math.round(technicalScore * 0.40 + communicationScore * 0.30 + relevanceScore * 0.30));

        StringBuilder feedback = new StringBuilder();
        if (overall >= 82) {
            feedback.append("Strong, well-structured answer with solid depth.");
        } else if (overall >= 65) {
            feedback.append("Good foundation, though adding concrete metrics and deeper tradeoffs would elevate this answer.");
        } else {
            feedback.append("Your answer is quite brief—expand with specific project examples, technical decisions, and measurable outcomes.");
        }
        if (!matchedKeywords.isEmpty()) {
            feedback.append(" Covered key points: ").append(String.join(", ", matchedKeywords.subList(0, Math.min(3, matchedKeywords.size())))).append(".");
        }

        StringBuilder assessment = new StringBuilder();
        assessment.append("Word count: ").append(wordCount).append(" words");
        if (timeSpentSeconds > 0) {
            assessment.append(" (").append(timeSpentSeconds).append("s)");
        }
        assessment.append(". ");
        if (!missedKeywords.isEmpty()) {
            assessment.append("To strengthen this response for a ")
                    .append(interview != null ? defaultIfBlank(interview.getTargetRole(), "target") : "target")
                    .append(" interview, explicitly address: ")
                    .append(String.join(", ", missedKeywords.subList(0, Math.min(3, missedKeywords.size()))))
                    .append(".");
        } else {
            assessment.append("Great alignment with the question's core rubric. Consider quantifying business or latency impact where possible.");
        }

        return new AnswerEvaluation(
                overall,
                technicalScore,
                communicationScore,
                relevanceScore,
                feedback.toString(),
                assessment.toString(),
                matchedKeywords,
                missedKeywords
        );
    }

    public InterviewSummary generateInterviewSummary(Interview interview, List<Question> questions, List<Answer> answers) {
        if (answers == null || answers.isEmpty()) {
            return new InterviewSummary(
                    0, 0, 0, 0,
                    "No answers were submitted yet for this interview.",
                    List.of("Complete the interview questions to unlock personalized strengths."),
                    List.of("Answer at least one question to receive targeted feedback.")
            );
        }

        int overallAvg = (int) Math.round(answers.stream().mapToInt(a -> a.getScore() == null ? 0 : a.getScore()).average().orElse(0));
        int techAvg = (int) Math.round(answers.stream().mapToInt(a -> a.getTechnicalScore() == null ? 0 : a.getTechnicalScore()).average().orElse(overallAvg));
        int commAvg = (int) Math.round(answers.stream().mapToInt(a -> a.getCommunicationScore() == null ? 0 : a.getCommunicationScore()).average().orElse(overallAvg));
        int relAvg = (int) Math.round(answers.stream().mapToInt(a -> a.getRelevanceScore() == null ? 0 : a.getRelevanceScore()).average().orElse(overallAvg));

        if (canCallLiveAI()) {
            try {
                return callWithTimeout(() -> {
                    try {
                        return generateSummaryWithAI(interview, answers, overallAvg, techAvg, commAvg, relAvg);
                    } catch (Exception ex) {
                        throw new RuntimeException(ex);
                    }
                });
            } catch (Exception e) {
                log.warn("AI summary generation fell back to aggregated summary ({})", e.getMessage());
            }
        }

        List<String> strengths = new ArrayList<>();
        if (techAvg >= 75) {
            strengths.add("Solid technical depth across core role concepts");
        }
        if (commAvg >= 75) {
            strengths.add("Clear, structured communication style");
        }
        if (relAvg >= 75) {
            strengths.add("Strong alignment with resume and job description keywords");
        }
        if (interview.getMatchedSkills() != null && !interview.getMatchedSkills().isEmpty()) {
            strengths.add("Demonstrated background in " + String.join(", ", interview.getMatchedSkills().subList(0, Math.min(3, interview.getMatchedSkills().size()))));
        }
        if (strengths.isEmpty()) {
            strengths.add("Completed " + answers.size() + " of " + questions.size() + " tailored interview prompts");
        }

        Set<String> improvements = new LinkedHashSet<>();
        if (techAvg < 78) {
            improvements.add("Go deeper on architectural tradeoffs, edge cases, and measurable system metrics");
        }
        if (commAvg < 78) {
            improvements.add("Use the STAR framework (Situation, Task, Action, Result) to structure stories crisply");
        }
        if (interview.getGapSkills() != null && !interview.getGapSkills().isEmpty()) {
            improvements.add("Prepare concrete examples or study notes for JD gap skills: "
                    + String.join(", ", interview.getGapSkills().subList(0, Math.min(3, interview.getGapSkills().size()))));
        }
        if (answers.size() < questions.size()) {
            improvements.add("Practice pacing so you can answer all " + questions.size() + " questions within the session");
        }
        if (improvements.isEmpty()) {
            improvements.add("Keep sharpening concise 2-minute executive summaries for senior-level follow-ups");
        }

        String summaryText = String.format(
                "You scored %d/100 across %d answered question(s) for %s%s. Technical depth averaged %d%%, communication %d%%, and resume/JD relevance %d%%.",
                overallAvg,
                answers.size(),
                defaultIfBlank(interview.getTargetRole(), "this role"),
                interview.getTargetCompany() != null && !interview.getTargetCompany().isBlank()
                        ? " (" + interview.getTargetCompany() + ")" : "",
                techAvg, commAvg, relAvg
        );

        return new InterviewSummary(
                overallAvg, techAvg, commAvg, relAvg,
                summaryText,
                strengths,
                new ArrayList<>(improvements)
        );
    }

    private InterviewSummary generateSummaryWithAI(
            Interview interview,
            List<Answer> answers,
            int overallAvg,
            int techAvg,
            int commAvg,
            int relAvg
    ) throws Exception {
        ChatClient chatClient = chatClientBuilder.build();
        StringBuilder qa = new StringBuilder();
        for (Answer a : answers) {
            qa.append("Q").append(a.getQuestionNumber()).append(": ").append(a.getQuestionText())
              .append("\nA (").append(a.getScore()).append("): ").append(a.getAnswerText()).append("\n");
        }

        String prompt = """
                Summarize this mock interview for %s (%s).
                Scores: Overall=%d, Tech=%d, Comm=%d, Fit=%d. Gaps: %s
                %s
                Return ONLY a JSON object with keys: summary (3 sentences), strengths (array of 3 strings), areasToImprove (array of 3 strings).
                """.formatted(
                defaultIfBlank(interview.getTargetRole(), "Software Engineer"),
                defaultIfBlank(interview.getTargetCompany(), "Target Company"),
                overallAvg, techAvg, commAvg, relAvg,
                interview.getGapSkills() == null ? "" : String.join(", ", interview.getGapSkills()),
                qa.toString()
        );

        String raw = chatClient.prompt().user(prompt).call().content();
        String jsonObj = extractJsonBlock(raw, '{', '}');
        Map<String, Object> parsed = objectMapper.readValue(jsonObj, new TypeReference<>() {});

        return new InterviewSummary(
                overallAvg, techAvg, commAvg, relAvg,
                stringVal(parsed.get("summary"), "Strong effort across the interview."),
                stringListVal(parsed.get("strengths")),
                stringListVal(parsed.get("areasToImprove"))
        );
    }

    private List<Question> generateTailoredFallbackQuestions(
            String role,
            String company,
            String level,
            String type,
            String difficulty,
            int count,
            ResumeAnalyzerService.ProfileAnalysis analysis
    ) {
        String companyNote = company.isBlank() ? "" : " at " + company;
        List<Question> techPool = new ArrayList<>();

        for (String skill : analysis.matchedSkills()) {
            techPool.add(buildQuestion(
                    "Your resume highlights " + skill + ". Walk me through a project where you used " + skill + " and explain one key tradeoff you made.",
                    "Resume Deep-Dive", "Medium", "Resume Deep-Dive",
                    List.of(skill, "Tradeoffs", "Architecture"),
                    "Pick one real project: explain scale/constraints, why you chose " + skill + ", bottlenecks hit, and measurable results.",
                    "In my recent " + role + " project, I used " + skill + " to handle core workloads where reliability and latency mattered. We evaluated alternatives, chose " + skill + " for maintainability and throughput, and added caching plus automated tests. That decision reduced error rates and improved response time by ~35%.",
                    List.of(skill, "Tradeoffs", "Metrics", "Architecture")
            ));
        }

        for (String gap : analysis.gapSkills()) {
            techPool.add(buildQuestion(
                    "This " + role + " role" + companyNote + " emphasizes " + gap + ", which isn't detailed on your resume. How does your current experience transfer to " + gap + ", and how would you ship safely with it in your first 30 days?",
                    "Skill Gap", "Hard", "JD Skill Gap",
                    List.of(gap, "Ramp-up Strategy", "Reliability"),
                    "Acknowledge the gap, map an analogous tool you know well, and outline testing and observability guardrails.",
                    "While I haven't used " + gap + " extensively in production yet, I've solved similar problems with adjacent tools in my stack. In my first 30 days, I would pair on an existing service, implement a small isolated feature behind integration tests and metrics, and review tradeoffs with the team before scaling usage.",
                    List.of(gap, "Transferable Experience", "Testing", "Observability")
            ));
        }

        techPool.addAll(roleSpecificPool(role, companyNote, level));
        techPool.addAll(systemDesignPool(role, companyNote));
        List<Question> hrPool = behavioralPool(role, companyNote, level);

        List<String> difficultyPlan = buildDifficultyPlan(difficulty, count);
        boolean hrOnly = type.equalsIgnoreCase("Behavioral") || type.equalsIgnoreCase("HR") || type.equalsIgnoreCase("Behavioral / HR");
        boolean techOnly = type.equalsIgnoreCase("Technical") || type.equalsIgnoreCase("System Design");
        boolean techAndHr = isTechnicalAndHrType(type);

        List<Question> selected = new ArrayList<>();
        Set<String> usedTexts = new LinkedHashSet<>();

        for (int i = 0; i < count; i++) {
            String targetDiff = difficultyPlan.get(i);
            boolean pickHr = hrOnly || (techAndHr && shouldPickHrSlot(i, count));
            List<Question> candidatePool;
            if (pickHr) {
                candidatePool = hrPool;
            } else if (type.equalsIgnoreCase("System Design")) {
                List<Question> sd = systemDesignPool(role, companyNote);
                candidatePool = sd;
            } else if (techOnly) {
                candidatePool = techPool;
            } else {
                candidatePool = techPool;
            }

            Question chosen = pickBestMatch(candidatePool, targetDiff, usedTexts);
            usedTexts.add(chosen.getQuestionText());

            Question copy = new Question();
            copy.setQuestionNumber(i + 1);
            copy.setQuestionText(chosen.getQuestionText());
            copy.setCategory(chosen.getCategory());
            copy.setDifficulty(difficulty.equalsIgnoreCase("Progressive") ? targetDiff : chosen.getDifficulty());
            copy.setFocusSource(chosen.getFocusSource());
            copy.setTargetSkills(new ArrayList<>(chosen.getTargetSkills()));
            copy.setHint(chosen.getHint());
            copy.setSampleAnswer(chosen.getSampleAnswer());
            copy.setExpectedPoints(new ArrayList<>(chosen.getExpectedPoints()));
            copy.setAnswered(false);
            selected.add(copy);
        }

        return selected;
    }

    private boolean isTechnicalAndHrType(String type) {
        if (type == null) {
            return true;
        }
        String t = type.toLowerCase(Locale.ROOT);
        return t.contains("technical + hr") || t.contains("mixed");
    }

    private boolean shouldPickHrSlot(int index, int totalCount) {
        if (totalCount == 2) {
            return index == 1;
        }
        // Roughly 1 in every 3 questions is an HR/Behavioral round prompt
        return (index % 3) == 2;
    }

    private List<String> buildDifficultyPlan(String difficulty, int count) {
        List<String> plan = new ArrayList<>();
        if (!"Progressive".equalsIgnoreCase(difficulty)) {
            String fixed = normalizeDifficulty(difficulty, "Medium");
            for (int i = 0; i < count; i++) {
                plan.add(fixed);
            }
            return plan;
        }
        if (count == 1) {
            plan.add("Medium");
            return plan;
        }
        if (count == 2) {
            plan.add("Easy");
            plan.add("Hard");
            return plan;
        }
        int easyEnd = Math.max(1, (int) Math.round(count * 0.34));
        int mediumEnd = Math.max(easyEnd + 1, (int) Math.round(count * 0.68));
        for (int i = 0; i < count; i++) {
            if (i < easyEnd) {
                plan.add("Easy");
            } else if (i < mediumEnd) {
                plan.add("Medium");
            } else {
                plan.add("Hard");
            }
        }
        return plan;
    }

    private Question pickBestMatch(List<Question> pool, String targetDiff, Set<String> usedTexts) {
        // 1. Unused question matching target difficulty
        for (Question q : pool) {
            if (!usedTexts.contains(q.getQuestionText()) && targetDiff.equalsIgnoreCase(q.getDifficulty())) {
                return q;
            }
        }
        // 2. Any unused question
        for (Question q : pool) {
            if (!usedTexts.contains(q.getQuestionText())) {
                return q;
            }
        }
        // 3. Matching difficulty even if pool wrapped
        for (Question q : pool) {
            if (targetDiff.equalsIgnoreCase(q.getDifficulty())) {
                return q;
            }
        }
        return pool.get(0);
    }

    private List<Question> roleSpecificPool(String role, String companyNote, String level) {
        String r = role.toLowerCase(Locale.ROOT);
        if (r.contains("python") || r.contains("django") || r.contains("fastapi") || r.contains("flask")) {
            return List.of(
                    buildQuestion(
                            "Explain the difference between a Python list, tuple, and set, and when you choose each in backend code.",
                            "Technical", "Easy", "Core Role",
                            List.of("Python", "Data Structures", "Complexity"),
                            "Compare mutability, ordering, and O(1) vs O(n) lookup performance.",
                            "Lists are mutable ordered sequences suited for dynamic collections, tuples are immutable sequences ideal for fixed records or dict keys, and sets use hashing for O(1) average membership checks and deduplication. In APIs, I use sets for fast permission or ID lookups rather than O(n) list scans.",
                            List.of("mutability", "O(1)", "hashing", "deduplication")),
                    buildQuestion(
                            "What are Python decorators and context managers (`with`), and where have you used them in production?",
                            "Technical", "Easy", "Core Role",
                            List.of("Python", "Decorators", "Context Managers"),
                            "Explain `functools.wraps`, `__enter__`/`__exit__`, and deterministic resource cleanup.",
                            "Decorators wrap functions to add cross-cutting behavior like timing, auth checks, or retries while preserving metadata with functools.wraps. Context managers guarantee deterministic setup and teardown via __enter__ and __exit__, which I use for database sessions, file handles, and distributed locks.",
                            List.of("functools.wraps", "__enter__", "cleanup", "retries")),
                    buildQuestion(
                            "How does the Python GIL affect CPU-bound vs I/O-bound workloads, and when do you choose asyncio, threading, or multiprocessing" + companyNote + "?",
                            "Technical", "Medium", "Core Role",
                            List.of("Python", "GIL", "Concurrency"),
                            "Explain how the Global Interpreter Lock serializes Python bytecode execution and how I/O waits release it.",
                            "The GIL allows only one thread to execute Python bytecode at a time, so threads don't speed up CPU-heavy loops. For high-concurrency I/O like HTTP or DB calls I use asyncio or threads because the GIL is released while waiting, whereas for CPU-bound tasks I use multiprocessing or worker queues.",
                            List.of("GIL", "asyncio", "multiprocessing", "I/O-bound")),
                    buildQuestion(
                            "In a Python API (FastAPI or Django)" + companyNote + ", how do you prevent SQL N+1 queries and validate request payloads safely?",
                            "Technical", "Medium", "Core Role",
                            List.of("FastAPI", "ORM", "SQL"),
                            "Cover `select_related`/`prefetch_related` or SQLAlchemy `joinedload`, Pydantic schemas, and connection pooling.",
                            "I prevent N+1 queries by logging query counts in tests and using eager loading like select_related/prefetch_related in Django or joinedload in SQLAlchemy. At the API boundary, I enforce strict Pydantic schemas for type validation and return clear 422 errors before hitting the database.",
                            List.of("N+1", "Pydantic", "eager loading", "pooling")),
                    buildQuestion(
                            "Compare Python generators and iterators with list comprehensions for large data pipelines. How do you keep memory bounded?",
                            "Technical", "Medium", "Core Role",
                            List.of("Python", "Generators", "Memory"),
                            "Discuss lazy evaluation with `yield` and streaming chunks instead of loading full payloads.",
                            "List comprehensions allocate the entire result in memory at once, which can OOM on large datasets. Generators evaluate lazily with yield, keeping memory O(1) per item. In ETL jobs, I stream database cursors or files in batches using generators.",
                            List.of("yield", "lazy evaluation", "memory", "streaming")),
                    buildQuestion(
                            "How do you profile and fix a sudden p99 latency spike or memory leak in a production Python service at the " + level + " level?",
                            "Technical", "Hard", "Core Role",
                            List.of("Profiling", "Latency", "Memory"),
                            "Cover py-spy/cProfile, tracemalloc, DB indexing, Redis caching, and Celery/async offloading.",
                            "First I inspect APM traces and logs to isolate whether latency is in DB queries, external APIs, or Python CPU time. I capture a flamegraph with py-spy and check allocations with tracemalloc, then mitigate via missing DB indexes, Redis caching with TTL, or moving heavy work to background Celery workers.",
                            List.of("py-spy", "tracemalloc", "caching", "async"))
            );
        }
        if (r.contains("react") || r.contains("front") || r.contains("ui") || r.contains("typescript")) {
            return List.of(
                    buildQuestion(
                            "Explain how React state, props, and `useEffect` dependencies work, and common pitfalls that cause infinite loops.",
                            "Technical", "Easy", "Core Role",
                            List.of("React", "Hooks", "State"),
                            "Contrast props vs local state and explain object/function identity in dependency arrays.",
                            "Props pass read-only data down from parents, while state manages mutable component data. useEffect runs after render whenever any dependency changes by reference, so creating new objects or updating unconditionally inside an effect causes infinite re-renders.",
                            List.of("props", "state", "dependencies", "re-renders")),
                    buildQuestion(
                            "How do you diagnose and prevent unnecessary re-renders in a complex React dashboard" + companyNote + "?",
                            "Technical", "Medium", "Core Role",
                            List.of("React", "Performance", "State"),
                            "Cover React DevTools Profiler, state colocation, memoization tradeoffs, and list virtualization.",
                            "I profile renders with React DevTools Profiler to find which state updates cascade down the tree. Usually colocating state closer to leaf components fixes most wasted renders, and for large tables or heavy charts I add virtualization and targeted React.memo/useMemo.",
                            List.of("Profiler", "memo", "state colocation", "virtualization")),
                    buildQuestion(
                            "How do you design TypeScript types, API error handling, and loading states cleanly across a frontend app?",
                            "Technical", "Medium", "Core Role",
                            List.of("TypeScript", "API", "UX"),
                            "Discuss discriminated unions, AbortController cancellation, error boundaries, and retry UX.",
                            "I model async states as discriminated unions (loading, error, success) so impossible UI states are caught at compile time. For network calls, I use AbortController to cancel stale requests on navigation and wrap routes in React Error Boundaries for graceful recovery.",
                            List.of("unions", "error boundary", "cancellation", "validation")),
                    buildQuestion(
                            "How would you optimize Core Web Vitals (LCP, INP, CLS) and bundle size for a data-heavy React SPA?",
                            "Technical", "Hard", "Core Role",
                            List.of("Web Vitals", "Bundle", "Caching"),
                            "Cover route-based code splitting, lazy loading, prefetching, layout reservation, and main-thread scheduling.",
                            "To improve LCP and INP, I split routes with React.lazy, inline critical CSS, preload hero assets, and defer non-critical scripts. I reserve explicit image/skeleton dimensions to keep CLS near zero and offload heavy data transforms from the main thread.",
                            List.of("code splitting", "lazy", "LCP", "INP"))
            );
        }
        return technicalPool(role, companyNote, level);
    }

    private List<Question> technicalPool(String role, String companyNote, String level) {
        return List.of(
                buildQuestion(
                        "Walk through a core technical project on your resume for this " + role + " role. What stack did you choose and why?",
                        "Technical", "Easy", "Core Role",
                        List.of("Architecture", "Stack", "Impact"),
                        "State the user problem, your stack choices, one tradeoff, and a measurable outcome.",
                        "In my main project, I built a REST API service handling user workflows and analytics. I chose a strongly typed backend with relational storage for transactional consistency and Redis for hot reads, which cut average latency by 35%.",
                        List.of("Problem", "Stack", "Tradeoff", "Outcome")),
                buildQuestion(
                        "How do you structure automated testing (unit, integration, end-to-end) to balance fast CI feedback with confidence?",
                        "Technical", "Easy", "Core Role",
                        List.of("Unit Testing", "CI/CD", "Quality"),
                        "Explain the testing pyramid, mocking boundaries vs real integration tests, and flaky-test prevention.",
                        "I keep fast unit tests for business rules, MockMvc/API integration tests for controller-to-DB contracts, and a lean E2E suite for critical user flows. That keeps CI feedback under a few minutes while catching serialization and regression bugs early.",
                        List.of("Unit Tests", "Integration Tests", "Mocking", "CI/CD")),
                buildQuestion(
                        "How do you design API contracts, versioning, and backward-compatible schema migrations when teams ship independently?",
                        "Technical", "Medium", "Core Role",
                        List.of("REST API", "Backward Compatibility", "Migrations"),
                        "Discuss additive changes, expand-and-contract DB migrations, idempotency keys, and contract testing.",
                        "I prefer additive API changes and expand-and-contract database migrations: add the new column, dual-write, backfill, switch reads, and only then drop the old column. For write endpoints, idempotency keys prevent duplicate side effects during retries.",
                        List.of("Versioning", "Expand-Contract", "Idempotency", "Testing")),
                buildQuestion(
                        "How do you evaluate security risks (authentication, authorization, input validation, secrets) before shipping a feature?",
                        "Technical", "Medium", "Core Role",
                        List.of("Security", "OAuth", "Validation"),
                        "Cover least privilege, token verification, ownership checks, and secret management.",
                        "Before shipping, I verify server-side authentication and per-resource ownership checks, validate and sanitize all inputs, parameterize queries, and keep API keys out of git via environment variables.",
                        List.of("Authentication", "Authorization", "Validation", "Least Privilege")),
                buildQuestion(
                        "For a " + level + " " + role + companyNote + ", how do you diagnose and resolve a sudden p99 latency spike in production without causing cascading failures?",
                        "Technical", "Hard", "Core Role",
                        List.of("Latency", "Observability", "Caching"),
                        "Walk through triage (metrics/logs/traces), isolating DB vs network bottlenecks, mitigation (circuit breakers/rate limits), and postmortem.",
                        "I start with dashboards and distributed traces to pinpoint whether the spike is in DB locks, downstream calls, or CPU saturation. Immediate mitigation uses timeouts, circuit breakers, or shedding non-critical traffic, followed by indexing/caching fixes and a blameless postmortem.",
                        List.of("Metrics", "Database Index", "Circuit Breaker", "Root Cause")),
                buildQuestion(
                        "Tell me about a subtle concurrency, race condition, or state-management bug you caught and how you prevented regressions.",
                        "Technical", "Hard", "Core Role",
                        List.of("Concurrency", "Debugging", "State Management"),
                        "Highlight reproduction steps, atomic/locking or optimistic concurrency fixes, and regression tests.",
                        "We had a race condition where concurrent requests read and overwrote the same balance. I reproduced it with parallel test threads, fixed it using atomic conditional updates/optimistic locking, and added a concurrency test to CI.",
                        List.of("Race Condition", "Atomicity", "Reproduce", "Regression Test"))
        );
    }

    private List<Question> behavioralPool(String role, String companyNote, String level) {
        return List.of(
                buildQuestion(
                        "[HR] Tell me about yourself and why you are excited about this " + role + " opportunity" + companyNote + ".",
                        "HR / Behavioral", "Easy", "HR / Behavioral",
                        List.of("Role Fit", "Communication", "Motivation"),
                        "Use Present -> Past -> Future in 45 seconds: current skills, one resume highlight, and why this role fits.",
                        "I'm a software engineer focused on building reliable web backends and clean user experiences. Recently I shipped APIs and automated test pipelines that cut response times by 35%. I'm excited about this role because I thrive in fast-moving teams where I can own features end-to-end.",
                        List.of("Present", "Highlight", "Motivation", "Role Fit")),
                buildQuestion(
                        "[HR] Describe a time you received constructive criticism or disagreed with a teammate on a " + role + " decision. How did you handle it?",
                        "HR / Behavioral", "Medium", "HR / Behavioral",
                        List.of("Collaboration", "STAR", "Feedback"),
                        "Use STAR: focus on data, listening to the other perspective, prototype alignment, and the measurable outcome.",
                        "Situation: A teammate and I disagreed on whether to add caching or rewrite a slow SQL query. Task: Choose the safest fix before release. Action: I benchmarked both approaches and shared query plans in a quick review. Result: We indexed the query first, cut latency by 60%, and avoided premature cache invalidation complexity.",
                        List.of("Situation", "Action", "Data-driven", "Result")),
                buildQuestion(
                        "[HR] Describe a tight deadline or shifting requirements" + companyNote + ". How did you prioritize and communicate tradeoffs?",
                        "HR / Behavioral", "Medium", "HR / Behavioral",
                        List.of("Prioritization", "Ownership", "Communication"),
                        "Explain how you scoped MVP vs deferrals, communicated tradeoffs early, and protected quality.",
                        "When requirements changed three days before a release, I listed must-have user flows vs nice-to-haves, aligned with stakeholders on a phased launch, and kept automated tests green on the core path. We shipped on time with zero critical bugs and delivered phase two the following sprint.",
                        List.of("Scope", "Stakeholders", "Tradeoffs", "Outcome")),
                buildQuestion(
                        "[HR] Tell me about a production mistake, missed target, or failed launch you owned at the " + level + " level. What changed afterward?",
                        "HR / Behavioral", "Hard", "HR / Behavioral",
                        List.of("Ownership", "Postmortem", "Growth"),
                        "Take ownership without blaming others—emphasize fast mitigation, blameless postmortem, and lasting guardrails.",
                        "During a schema deploy, an unindexed filter caused high DB CPU. I immediately rolled back the traffic change to restore service within 10 minutes, ran a blameless postmortem, and added migration review plus staging load checks to our CI pipeline so it never recurred.",
                        List.of("Ownership", "Root Cause", "Process Improvement", "Result"))
        );
    }

    private List<Question> systemDesignPool(String role, String companyNote) {
        return List.of(
                buildQuestion(
                        "Design a scalable analytics & real-time feedback pipeline for a " + role + " platform" + companyNote + " handling 10x traffic spikes.",
                        "System Design", "Hard", "Core Role",
                        List.of("System Design", "Caching", "Queueing"),
                        "Cover requirements, scale estimates, API gateway, async queues, caching, DB partitioning, and degradation.",
                        "I would separate synchronous submission from heavy aggregation using an API gateway and an async message queue (Kafka/SQS). Workers persist raw events to partitioned storage, update cached aggregates in Redis, and serve dashboards in <50ms even during traffic spikes.",
                        List.of("Throughput", "Queue", "Cache", "Partitioning")),
                buildQuestion(
                        "How would you design rate limiting, timeouts, and graceful AI fallback when an upstream LLM API degrades or runs out of quota?",
                        "System Design", "Hard", "Core Role",
                        List.of("Distributed Systems", "Resilience", "Fallback"),
                        "Discuss token-bucket rate limiting, bounded timeouts, circuit breakers, and deterministic fallback responses.",
                        "I would place a token-bucket rate limiter per user, enforce strict 8–10s timeouts with no blind retries on 429 quota errors, and trip a circuit breaker with a cooldown window that routes to a fast deterministic local rubric so users never experience hangs.",
                        List.of("Rate Limiting", "Circuit Breaker", "Timeout", "Fallback"))
        );
    }

    private Question buildQuestion(
            String text,
            String category,
            String difficulty,
            String focusSource,
            List<String> targetSkills,
            String hint,
            String sampleAnswer,
            List<String> expectedPoints
    ) {
        Question q = new Question();
        q.setQuestionText(text);
        q.setCategory(category);
        q.setDifficulty(difficulty);
        q.setFocusSource(focusSource);
        q.setTargetSkills(targetSkills);
        q.setHint(hint);
        q.setSampleAnswer(sampleAnswer);
        q.setExpectedPoints(expectedPoints);
        return q;
    }

    private String buildDefaultSampleAnswer(String category, List<String> targetSkills, String role) {
        String skills = (targetSkills == null || targetSkills.isEmpty()) ? role : String.join(", ", targetSkills);
        if (category != null && category.toLowerCase(Locale.ROOT).contains("hr")) {
            return "Use STAR: briefly set the Situation and your Task, explain the specific Actions you took around " + skills + ", and finish with a measurable Result and lesson learned.";
        }
        return "Start with a direct technical summary of " + skills + ", explain a concrete tradeoff from a real project, and quantify the reliability or latency impact.";
    }

    private String normalizeDifficulty(String raw, String fallback) {
        if (raw == null || raw.isBlank()) {
            return fallback;
        }
        String lower = raw.trim().toLowerCase(Locale.ROOT);
        if (lower.startsWith("easy")) return "Easy";
        if (lower.startsWith("hard")) return "Hard";
        if (lower.startsWith("med")) return "Medium";
        return fallback;
    }

    private String extractJsonBlock(String raw, char open, char close) {
        if (raw == null) {
            throw new IllegalArgumentException("Empty AI response");
        }
        int start = raw.indexOf(open);
        int end = raw.lastIndexOf(close);
        if (start >= 0 && end > start) {
            return raw.substring(start, end + 1);
        }
        throw new IllegalArgumentException("No JSON block found in AI response");
    }

    private int clampCount(Integer count) {
        if (count == null) {
            return 5;
        }
        return Math.max(1, Math.min(20, count));
    }

    private int clampScore(int score) {
        return Math.max(0, Math.min(100, score));
    }

    private String defaultIfBlank(String value, String fallback) {
        return value == null || value.isBlank() ? fallback : value.trim();
    }

    private String stringVal(Object obj, String fallback) {
        return obj == null ? fallback : String.valueOf(obj).trim();
    }

    private int intVal(Object obj, int fallback) {
        if (obj instanceof Number num) {
            return num.intValue();
        }
        if (obj != null) {
            try {
                return Integer.parseInt(String.valueOf(obj).trim());
            } catch (NumberFormatException ignored) {
            }
        }
        return fallback;
    }

    private List<String> stringListVal(Object obj) {
        List<String> result = new ArrayList<>();
        if (obj instanceof List<?> list) {
            for (Object item : list) {
                if (item != null && !String.valueOf(item).isBlank()) {
                    result.add(String.valueOf(item).trim());
                }
            }
        }
        return result;
    }

    public record AnswerEvaluation(
            int score,
            int technicalScore,
            int communicationScore,
            int relevanceScore,
            String feedback,
            String assessment,
            List<String> matchedKeywords,
            List<String> missedKeywords
    ) {
    }

    public record InterviewSummary(
            int overallScore,
            int technicalScore,
            int communicationScore,
            int relevanceScore,
            String summary,
            List<String> strengths,
            List<String> areasToImprove
    ) {
    }
}
