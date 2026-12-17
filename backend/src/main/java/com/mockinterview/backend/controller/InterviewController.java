package com.mockinterview.backend.controller;

import com.mockinterview.backend.dto.InterviewRequest;
import com.mockinterview.backend.dto.ProfileAnalysisRequest;
import com.mockinterview.backend.service.AuthContextService;
import com.mockinterview.backend.service.InterviewService;
import com.mockinterview.backend.service.ResumeAnalyzerService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.Map;

@RestController
@RequestMapping("/api/interviews")
public class InterviewController {

    private final InterviewService interviewService;
    private final ResumeAnalyzerService resumeAnalyzerService;
    private final AuthContextService authContextService;

    public InterviewController(
            InterviewService interviewService,
            ResumeAnalyzerService resumeAnalyzerService,
            AuthContextService authContextService
    ) {
        this.interviewService = interviewService;
        this.resumeAnalyzerService = resumeAnalyzerService;
        this.authContextService = authContextService;
    }

    @GetMapping
    public ResponseEntity<?> getAllInterviews(HttpServletRequest httpRequest) {
        String userId = authContextService.resolveUserId(httpRequest);
        return ResponseEntity.ok(interviewService.getAllInterviews(userId));
    }

    @PostMapping
    public ResponseEntity<?> createInterview(@RequestBody InterviewRequest request, HttpServletRequest httpRequest) {
        String userId = authContextService.resolveUserId(httpRequest);
        return ResponseEntity.ok(interviewService.createInterview(request, userId));
    }

    @PostMapping("/analyze-profile")
    public ResponseEntity<?> analyzeProfile(@RequestBody ProfileAnalysisRequest request) {
        return ResponseEntity.ok(interviewService.analyzeProfile(request));
    }

    @PostMapping(value = "/parse-resume", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<?> parseResume(@RequestParam("file") MultipartFile file) {
        try {
            String text = resumeAnalyzerService.extractText(file);
            return ResponseEntity.ok(Map.of(
                    "fileName", file.getOriginalFilename() == null ? "resume" : file.getOriginalFilename(),
                    "text", text,
                    "detectedSkills", resumeAnalyzerService.extractSkills(text)
            ));
        } catch (IOException e) {
            return ResponseEntity.badRequest().body(Map.of("error", "Could not read resume file: " + e.getMessage()));
        }
    }

    @GetMapping("/{id}")
    public ResponseEntity<?> getInterviewById(@PathVariable String id) {
        return interviewService.getInterviewDetails(id)
                .<ResponseEntity<?>>map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @GetMapping("/{id}/questions")
    public ResponseEntity<?> getInterviewQuestions(@PathVariable String id) {
        return ResponseEntity.ok(interviewService.getInterviewQuestions(id));
    }

    @PostMapping("/{id}/complete")
    public ResponseEntity<?> completeInterview(@PathVariable String id) {
        return interviewService.completeInterview(id)
                .<ResponseEntity<?>>map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<?> deleteInterview(@PathVariable String id) {
        interviewService.deleteInterview(id);
        return ResponseEntity.ok(Map.of("deleted", true, "id", id));
    }
}
