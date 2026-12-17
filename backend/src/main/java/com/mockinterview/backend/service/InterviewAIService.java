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

@Service
public class InterviewAIService {

    private static final Logger log = LoggerFactory.getLogger(InterviewAIService.class);
    private final ObjectMapper objectMapper = new ObjectMapper();

    @Autowired(required = false)
    private ChatClient.Builder chatClientBuilder;

    @Value("${spring.ai.openai.api-key:your-openai-api-key}")
    private String apiKey;

    public boolean isAIEnabled() {
        return chatClientBuilder != null
                && apiKey != null
                && !apiKey.isBlank()
                && !apiKey.equals("your-openai-api-key")
                && !apiKey.equals("your-openai-api-key-here")
                && !apiKey.equals("your-production-openai-api-key");
    }

    public List<Question> generateQuestions(InterviewRequest request, ResumeAnalyzerService.ProfileAnalysis analysis) {
        int count = clampCount(request.getNumberOfQuestions());
        String role = defaultIfBlank(request.getTargetRole(), "Software Engineer");
        String type = defaultIfBlank(request.getInterviewType(), "Technical");
        String difficulty = defaultIfBlank(request.getDifficulty(), "Medium");
        String level = defaultIfBlank(request.getExperienceLevel(), "Mid-Level");
        String company = defaultIfBlank(request.getTargetCompany(), "");

        if (isAIEnabled()) {
            try {
                List<Question> aiQuestions = generateQuestionsWithAI(request, analysis, count, role, type, difficulty, level, company);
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
                log.warn("AI question generation failed ({}); falling back to tailored generator.", e.getMessage());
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
        String resumeSnippet = analysis.resumeSummary().isBlank() ? "Not provided" : analysis.resumeSummary();
        String jdSnippet = request.getJobDescription() == null || request.getJobDescription().isBlank()
                ? "Not provided"
                : request.getJobDescription().substring(0, Math.min(1200, request.getJobDescription().length()));

        String prompt = """
                You are an expert technical interviewer. Generate %d %s-level %s interview questions (difficulty: %s) for a %s%s.
                Candidate Resume Summary: %s
                Matched Skills: %s
                JD Skill Gaps to probe: %s
                Job Description Excerpt: %s

                Return ONLY a JSON array of %d objects with keys:
                - "questionText": string
                - "category": string (e.g., Technical, Behavioral, System Design, Skill Gap, Resume Deep-Dive)
                - "focusSource": string (one of: "Resume Deep-Dive", "JD Skill Gap", "Core Role", "Behavioral")
                - "targetSkills": array of 1-3 skill strings
                - "hint": string (1-2 sentence actionable coaching hint)
                - "expectedPoints": array of 3-4 key concepts a strong answer should cover
                """.formatted(
                count,
                level,
                type,
                difficulty,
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
        List<Question> questions = new ArrayList<>();
        int index = 1;
        for (Map<String, Object> item : parsed) {
            String text = stringVal(item.get("questionText"), "");
            if (text.isBlank()) {
                continue;
            }
            Question q = new Question();
            q.setQuestionNumber(index++);
            q.setQuestionText(text);
            q.setCategory(stringVal(item.get("category"), type));
            q.setDifficulty(difficulty);
            q.setFocusSource(stringVal(item.get("focusSource"), "Core Role"));
            q.setTargetSkills(stringListVal(item.get("targetSkills")));
            q.setHint(stringVal(item.get("hint"), "Structure your answer with concrete examples and tradeoffs."));
            q.setExpectedPoints(stringListVal(item.get("expectedPoints")));
            q.setAnswered(false);
            questions.add(q);
        }
        return questions;
    }

    public AnswerEvaluation evaluateAnswer(Question question, Interview interview, String answerText, int timeSpentSeconds) {
        String qText = question != null ? question.getQuestionText() : "Describe your technical experience.";
        if (isAIEnabled()) {
            try {
                return evaluateAnswerWithAI(qText, question, interview, answerText, timeSpentSeconds);
            } catch (Exception e) {
                log.warn("AI answer evaluation failed ({}); using deterministic evaluator.", e.getMessage());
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
                Evaluate this mock interview answer for a %s role.
                Question: %s
                Target Skills: %s
                Expected Points: %s
                Time Spent (seconds): %d
                Candidate Answer: %s

                Return ONLY a JSON object with keys:
                - "score": integer 0-100
                - "technicalScore": integer 0-100
                - "communicationScore": integer 0-100
                - "relevanceScore": integer 0-100
                - "feedback": string (2-3 crisp sentences)
                - "assessment": string (detailed strengths & concrete improvement advice)
                - "matchedKeywords": array of strings covered well
                - "missedKeywords": array of strings to add next time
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

        // Depth score from length and concrete engineering/impact indicators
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

        // Communication score from structure, sentence variety, and STAR cues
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

        // Relevance score against targetSkills & expectedPoints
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

        if (isAIEnabled()) {
            try {
                return generateSummaryWithAI(interview, questions, answers, overallAvg, techAvg, commAvg, relAvg);
            } catch (Exception e) {
                log.warn("AI summary generation failed ({}); using aggregated summary.", e.getMessage());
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
            List<Question> questions,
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
              .append("\nA (Score ").append(a.getScore()).append("): ").append(a.getAnswerText()).append("\n\n");
        }

        String prompt = """
                Summarize this mock interview for %s (%s).
                Aggregated Scores: Overall=%d, Technical=%d, Communication=%d, Relevance=%d.
                JD Gap Skills: %s
                Q&A Transcript:
                %s

                Return ONLY a JSON object with keys:
                - "summary": string (3-4 sentences)
                - "strengths": array of 3 concise strings
                - "areasToImprove": array of 3 actionable strings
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
        List<Question> pool = new ArrayList<>();
        String companyNote = company.isBlank() ? "" : " at " + company;

        // 1. Resume Deep-Dive questions for matched skills
        for (String skill : analysis.matchedSkills()) {
            pool.add(buildQuestion(
                    "Your resume highlights " + skill + ". Walk me through the most complex production problem you solved using " + skill + " and the key architectural tradeoffs you made.",
                    "Resume Deep-Dive",
                    difficulty,
                    "Resume Deep-Dive",
                    List.of(skill, "Tradeoffs", "Architecture"),
                    "Pick one real project from your resume: explain scale/constraints, why you chose " + skill + ", what broke or bottlenecked, and measurable results.",
                    List.of(skill, "Tradeoffs", "Metrics", "Architecture")
            ));
        }

        // 2. JD Skill-Gap questions for skills in JD missing from resume
        for (String gap : analysis.gapSkills()) {
            pool.add(buildQuestion(
                    "This " + role + " role" + companyNote + " emphasizes " + gap + ", which isn't prominently detailed on your resume. How does your current experience transfer to " + gap + ", and how would you design a reliable solution with it in your first 30 days?",
                    "Skill Gap",
                    difficulty,
                    "JD Skill Gap",
                    List.of(gap, "Ramp-up Strategy", "Reliability"),
                    "Acknowledge the gap honestly, map an analogous technology you already know, and outline concrete testing/observability guardrails.",
                    List.of(gap, "Transferable Experience", "Testing", "Observability")
            ));
        }

        // 3. Role & Type-specific core questions
        if (type.equalsIgnoreCase("Behavioral")) {
            pool.addAll(behavioralPool(role, companyNote, level, difficulty));
        } else if (type.equalsIgnoreCase("System Design")) {
            pool.addAll(systemDesignPool(role, companyNote, level, difficulty));
        } else if (type.equalsIgnoreCase("Mixed")) {
            pool.addAll(technicalPool(role, companyNote, level, difficulty));
            pool.addAll(behavioralPool(role, companyNote, level, difficulty));
            pool.addAll(systemDesignPool(role, companyNote, level, difficulty));
        } else {
            pool.addAll(technicalPool(role, companyNote, level, difficulty));
            pool.addAll(systemDesignPool(role, companyNote, level, difficulty));
        }

        List<Question> selected = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            Question template = pool.get(i % pool.size());
            Question copy = new Question();
            copy.setQuestionNumber(i + 1);
            copy.setQuestionText(template.getQuestionText());
            copy.setCategory(template.getCategory());
            copy.setDifficulty(difficulty);
            copy.setFocusSource(template.getFocusSource());
            copy.setTargetSkills(new ArrayList<>(template.getTargetSkills()));
            copy.setHint(template.getHint());
            copy.setExpectedPoints(new ArrayList<>(template.getExpectedPoints()));
            copy.setAnswered(false);
            selected.add(copy);
        }
        return selected;
    }

    private List<Question> technicalPool(String role, String companyNote, String level, String difficulty) {
        return List.of(
                buildQuestion(
                        "For a " + level + " " + role + companyNote + ", how do you diagnose and resolve a sudden p99 latency spike in production without causing cascading failures?",
                        "Technical", difficulty, "Core Role",
                        List.of("Latency", "Observability", "Caching"),
                        "Walk through triage (metrics/logs/traces), isolating DB vs network vs GC/CPU bottlenecks, mitigation (circuit breakers/rate limits), and postmortem.",
                        List.of("Metrics", "Database Index", "Circuit Breaker", "Root Cause")
                ),
                buildQuestion(
                        "How do you design API contracts, versioning, and backward-compatible schema migrations when multiple teams ship independently?",
                        "Technical", difficulty, "Core Role",
                        List.of("REST API", "Backward Compatibility", "Migrations"),
                        "Discuss additive changes, expand-and-contract DB migrations, idempotency keys, and contract testing.",
                        List.of("Versioning", "Expand-Contract", "Idempotency", "Testing")
                ),
                buildQuestion(
                        "Describe how you structure automated testing (unit, integration, end-to-end) to balance fast CI feedback with high production confidence.",
                        "Technical", difficulty, "Core Role",
                        List.of("Unit Testing", "CI/CD", "Quality"),
                        "Explain the testing pyramid, mocking boundaries vs real containers, and flaky-test prevention.",
                        List.of("Unit Tests", "Integration Tests", "Mocking", "CI/CD")
                ),
                buildQuestion(
                        "Tell me about a subtle concurrency, race condition, or state-management bug you caught and how you prevented regressions.",
                        "Technical", difficulty, "Core Role",
                        List.of("Concurrency", "Debugging", "State Management"),
                        "Highlight reproduction steps, locking/atomic or immutable state fixes, and regression tests.",
                        List.of("Race Condition", "Atomicity", "Reproduce", "Regression Test")
                ),
                buildQuestion(
                        "How do you evaluate security risks (authentication, authorization, input validation, secrets handling) before shipping a new feature?",
                        "Technical", difficulty, "Core Role",
                        List.of("Security", "OAuth", "Validation"),
                        "Cover least privilege, token verification, OWASP Top 10 checks, and secret rotation.",
                        List.of("Authentication", "Authorization", "Validation", "Least Privilege")
                )
        );
    }

    private List<Question> behavioralPool(String role, String companyNote, String level, String difficulty) {
        return List.of(
                buildQuestion(
                        "Tell me about a time you disagreed with a teammate or stakeholder on a technical direction for a " + role + " project. How did you resolve it?",
                        "Behavioral", difficulty, "Behavioral",
                        List.of("Collaboration", "STAR", "Decision Making"),
                        "Use STAR: focus on data, listening to the other perspective, prototype/RFC alignment, and the measurable outcome.",
                        List.of("Situation", "Action", "Data-driven", "Result")
                ),
                buildQuestion(
                        "Describe a high-stakes deadline or production incident" + companyNote + " where requirements changed mid-flight. How did you reprioritize?",
                        "Behavioral", difficulty, "Behavioral",
                        List.of("Prioritization", "Ownership", "Communication"),
                        "Explain how you scoped MVP vs deferrals, communicated tradeoffs early to stakeholders, and protected quality.",
                        List.of("Scope", "Stakeholders", "Tradeoffs", "Outcome")
                ),
                buildQuestion(
                        "Tell me about a mistake or failed launch you owned at the " + level + " level. What changed in your team's process afterward?",
                        "Behavioral", difficulty, "Behavioral",
                        List.of("Ownership", "Postmortem", "Growth"),
                        "Avoid blaming others—emphasize fast mitigation, blameless postmortem actions, and lasting engineering guardrails.",
                        List.of("Ownership", "Root Cause", "Process Improvement", "Result")
                ),
                buildQuestion(
                        "How have you mentored teammates or raised engineering standards across your team?",
                        "Behavioral", difficulty, "Behavioral",
                        List.of("Mentoring", "Leadership", "Code Review"),
                        "Give a concrete example of code reviews, design docs, pairing, or onboarding improvements.",
                        List.of("Mentoring", "Feedback", "Documentation", "Impact")
                )
        );
    }

    private List<Question> systemDesignPool(String role, String companyNote, String level, String difficulty) {
        return List.of(
                buildQuestion(
                        "Design a scalable interview analytics & real-time feedback pipeline for a " + role + " platform" + companyNote + " handling 10x traffic spikes.",
                        "System Design", difficulty, "Core Role",
                        List.of("System Design", "Caching", "Queueing"),
                        "Start with requirements & scale estimates, then cover API gateway, async queues, caching, DB partitioning, and graceful degradation.",
                        List.of("Throughput", "Queue", "Cache", "Partitioning")
                ),
                buildQuestion(
                        "How would you design rate limiting, idempotency, and graceful AI fallback when an upstream LLM API degrades or times out?",
                        "System Design", difficulty, "Core Role",
                        List.of("Distributed Systems", "Resilience", "Fallback"),
                        "Discuss token-bucket rate limiting, timeouts with jittered retries, circuit breakers, and deterministic fallback responses.",
                        List.of("Rate Limiting", "Circuit Breaker", "Timeout", "Fallback")
                )
        );
    }

    private Question buildQuestion(
            String text,
            String category,
            String difficulty,
            String focusSource,
            List<String> targetSkills,
            String hint,
            List<String> expectedPoints
    ) {
        Question q = new Question();
        q.setQuestionText(text);
        q.setCategory(category);
        q.setDifficulty(difficulty);
        q.setFocusSource(focusSource);
        q.setTargetSkills(targetSkills);
        q.setHint(hint);
        q.setExpectedPoints(expectedPoints);
        return q;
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
