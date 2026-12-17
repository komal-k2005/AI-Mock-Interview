package com.mockinterview.backend;

import com.mockinterview.backend.service.ResumeAnalyzerService;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;

import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.*;

class ResumeAnalyzerServiceTest {

    private final ResumeAnalyzerService analyzer = new ResumeAnalyzerService();

    @Test
    void analyze_identifiesMatchedAndGapSkills() {
        String resume = "Built microservices with Java, Spring Boot, PostgreSQL, and Docker.";
        String jd = "Seeking a Senior Java Engineer skilled in Java, Spring Boot, Kubernetes, and Kafka.";

        ResumeAnalyzerService.ProfileAnalysis analysis = analyzer.analyze(
                "Senior Java Engineer", "Acme", "Senior", resume, jd
        );

        assertTrue(analysis.matchedSkills().contains("Java"));
        assertTrue(analysis.matchedSkills().contains("Spring Boot"));
        assertTrue(analysis.gapSkills().contains("Kubernetes"));
        assertTrue(analysis.gapSkills().contains("Kafka"));
        assertTrue(analysis.matchScore() > 0 && analysis.matchScore() <= 100);
        assertFalse(analysis.focusAreas().isEmpty());
    }

    @Test
    void extractText_readsPlainTextResumeUpload() throws Exception {
        MockMultipartFile file = new MockMultipartFile(
                "file",
                "resume.txt",
                "text/plain",
                "React TypeScript Tailwind CSS developer".getBytes(StandardCharsets.UTF_8)
        );

        String extracted = analyzer.extractText(file);
        assertEquals("React TypeScript Tailwind CSS developer", extracted);
        assertTrue(analyzer.extractSkills(extracted).contains("React"));
        assertTrue(analyzer.extractSkills(extracted).contains("TypeScript"));
    }
}
