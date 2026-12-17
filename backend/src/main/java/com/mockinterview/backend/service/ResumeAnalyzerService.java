package com.mockinterview.backend.service;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Extracts text from uploaded resumes and performs deterministic skill/keyword
 * matching between a candidate's resume and a target job description.
 */
@Service
public class ResumeAnalyzerService {

    private static final Map<String, String> SKILL_CATALOG = buildSkillCatalog();

    private static Map<String, String> buildSkillCatalog() {
        Map<String, String> catalog = new LinkedHashMap<>();
        String[] skills = {
                "Java", "Spring Boot", "Spring AI", "Python", "Django", "FastAPI", "Flask",
                "JavaScript", "TypeScript", "React", "Next.js", "Angular", "Vue", "Node.js",
                "Express", "HTML", "CSS", "Tailwind CSS", "SQL", "MySQL", "PostgreSQL",
                "MongoDB", "Redis", "Firestore", "Firebase", "Elasticsearch", "Kafka",
                "RabbitMQ", "Docker", "Kubernetes", "AWS", "GCP", "Azure", "Terraform",
                "CI/CD", "GitHub Actions", "Git", "REST API", "GraphQL", "gRPC",
                "Microservices", "System Design", "Distributed Systems", "Caching",
                "Load Balancing", "OAuth", "JWT", "Unit Testing", "JUnit", "Jest",
                "Playwright", "Cypress", "Machine Learning", "LLM", "RAG", "OpenAI",
                "Data Structures", "Algorithms", "Linux", "Agile", "Scrum", "Leadership",
                "Mentoring", "C++", "C#", ".NET", "Go", "Rust", "Ruby", "PHP", "Swift", "Kotlin"
        };
        for (String skill : skills) {
            catalog.put(skill.toLowerCase(Locale.ROOT), skill);
        }
        return catalog;
    }

    public String extractText(MultipartFile file) throws IOException {
        if (file == null || file.isEmpty()) {
            return "";
        }
        String name = file.getOriginalFilename() == null ? "" : file.getOriginalFilename().toLowerCase(Locale.ROOT);
        byte[] bytes = file.getBytes();
        if (name.endsWith(".pdf")) {
            try (PDDocument document = Loader.loadPDF(bytes)) {
                PDFTextStripper stripper = new PDFTextStripper();
                return normalizeWhitespace(stripper.getText(document));
            }
        }
        return normalizeWhitespace(new String(bytes, StandardCharsets.UTF_8));
    }

    public ProfileAnalysis analyze(String targetRole, String targetCompany, String experienceLevel,
                                   String resumeText, String jobDescription) {
        List<String> resumeSkills = extractSkills(resumeText);
        List<String> jdSkills = extractSkills(jobDescription);

        // If JD was omitted, infer baseline skills from the target role
        if (jdSkills.isEmpty() && targetRole != null && !targetRole.isBlank()) {
            jdSkills = inferSkillsForRole(targetRole);
        }

        Set<String> resumeLower = new LinkedHashSet<>();
        for (String s : resumeSkills) {
            resumeLower.add(s.toLowerCase(Locale.ROOT));
        }

        List<String> matched = new ArrayList<>();
        List<String> gaps = new ArrayList<>();
        for (String jdSkill : jdSkills) {
            if (resumeLower.contains(jdSkill.toLowerCase(Locale.ROOT))) {
                matched.add(jdSkill);
            } else {
                gaps.add(jdSkill);
            }
        }

        Set<String> jdLower = new LinkedHashSet<>();
        for (String s : jdSkills) {
            jdLower.add(s.toLowerCase(Locale.ROOT));
        }
        List<String> resumeHighlights = new ArrayList<>();
        for (String rSkill : resumeSkills) {
            if (!jdLower.contains(rSkill.toLowerCase(Locale.ROOT))) {
                resumeHighlights.add(rSkill);
            }
        }

        int matchScore = computeMatchScore(resumeText, jobDescription, matched, jdSkills, resumeSkills);
        List<String> focusAreas = buildFocusAreas(targetRole, matched, gaps, resumeHighlights);
        String summary = summarizeText(resumeText, 320);

        return new ProfileAnalysis(
                matchScore,
                resumeSkills,
                jdSkills,
                matched,
                gaps,
                resumeHighlights,
                focusAreas,
                summary
        );
    }

    public List<String> extractSkills(String text) {
        if (text == null || text.isBlank()) {
            return List.of();
        }
        String normalized = " " + text.toLowerCase(Locale.ROOT) + " ";
        List<String> found = new ArrayList<>();
        for (Map.Entry<String, String> entry : SKILL_CATALOG.entrySet()) {
            String key = entry.getKey();
            String regex = "(?<![a-z0-9])" + Pattern.quote(key) + "(?![a-z0-9])";
            if (Pattern.compile(regex).matcher(normalized).find()) {
                found.add(entry.getValue());
            }
        }
        return found;
    }

    private List<String> inferSkillsForRole(String targetRole) {
        String r = targetRole.toLowerCase(Locale.ROOT);
        List<String> inferred = new ArrayList<>();
        if (r.contains("java") || r.contains("spring") || r.contains("backend")) {
            inferred.addAll(List.of("Java", "Spring Boot", "REST API", "SQL", "Microservices", "Docker", "Unit Testing"));
        } else if (r.contains("front") || r.contains("react") || r.contains("ui")) {
            inferred.addAll(List.of("JavaScript", "TypeScript", "React", "HTML", "CSS", "Tailwind CSS", "REST API", "Jest"));
        } else if (r.contains("full")) {
            inferred.addAll(List.of("JavaScript", "React", "Node.js", "Java", "SQL", "REST API", "Docker", "System Design"));
        } else if (r.contains("data") || r.contains("ml") || r.contains("ai")) {
            inferred.addAll(List.of("Python", "SQL", "Machine Learning", "LLM", "RAG", "Docker", "System Design"));
        } else if (r.contains("devops") || r.contains("cloud") || r.contains("sre")) {
            inferred.addAll(List.of("Docker", "Kubernetes", "AWS", "Terraform", "CI/CD", "Linux", "Distributed Systems"));
        } else {
            inferred.addAll(List.of("System Design", "Data Structures", "Algorithms", "REST API", "SQL", "Git"));
        }
        return inferred;
    }

    private int computeMatchScore(String resumeText, String jdText, List<String> matched,
                                  List<String> jdSkills, List<String> resumeSkills) {
        if ((resumeText == null || resumeText.isBlank())) {
            return 0;
        }
        if (!jdSkills.isEmpty()) {
            double ratio = (double) matched.size() / jdSkills.size();
            int base = (int) Math.round(ratio * 80);
            int bonus = Math.min(20, resumeSkills.size() * 2);
            return Math.max(15, Math.min(98, base + bonus));
        }
        return Math.min(85, 35 + resumeSkills.size() * 6);
    }

    private List<String> buildFocusAreas(String targetRole, List<String> matched,
                                         List<String> gaps, List<String> resumeHighlights) {
        List<String> areas = new ArrayList<>();
        if (!gaps.isEmpty()) {
            areas.add("Bridge JD gaps: " + String.join(", ", gaps.subList(0, Math.min(3, gaps.size()))));
        }
        if (!matched.isEmpty()) {
            areas.add("Deep-dive strengths: " + String.join(", ", matched.subList(0, Math.min(3, matched.size()))));
        }
        if (!resumeHighlights.isEmpty()) {
            areas.add("Transferable skills: " + String.join(", ", resumeHighlights.subList(0, Math.min(2, resumeHighlights.size()))));
        }
        if (areas.isEmpty()) {
            areas.add("Core " + (targetRole == null || targetRole.isBlank() ? "Engineering" : targetRole) + " fundamentals");
        }
        return areas;
    }

    public String summarizeText(String text, int maxLength) {
        if (text == null || text.isBlank()) {
            return "";
        }
        String clean = normalizeWhitespace(text);
        if (clean.length() <= maxLength) {
            return clean;
        }
        return clean.substring(0, maxLength).trim() + "...";
    }

    private String normalizeWhitespace(String input) {
        if (input == null) {
            return "";
        }
        return input.replace("\r\n", "\n").replaceAll("[ \\t]+", " ").replaceAll("\\n{3,}", "\n\n").trim();
    }

    public record ProfileAnalysis(
            int matchScore,
            List<String> resumeSkills,
            List<String> jdSkills,
            List<String> matchedSkills,
            List<String> gapSkills,
            List<String> resumeHighlights,
            List<String> focusAreas,
            String resumeSummary
    ) {
    }
}
