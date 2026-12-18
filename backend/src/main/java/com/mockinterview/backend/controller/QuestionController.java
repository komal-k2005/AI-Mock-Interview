package com.mockinterview.backend.controller;

import com.mockinterview.backend.dto.AnswerRequest;
import com.mockinterview.backend.service.QuestionService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/questions")
public class QuestionController {

    private final QuestionService questionService;

    public QuestionController(QuestionService questionService) {
        this.questionService = questionService;
    }

    @PostMapping("/{id}/answer")
    public ResponseEntity<?> submitAnswer(@PathVariable String id, @RequestBody AnswerRequest request) {
        return ResponseEntity.ok(questionService.submitAnswer(id, request));
    }

    @GetMapping("/{id}/hint")
    public ResponseEntity<?> getHint(@PathVariable String id) {
        return questionService.getHint(id)
                .<ResponseEntity<?>>map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @GetMapping("/{id}/sample-answer")
    public ResponseEntity<?> getSampleAnswer(@PathVariable String id) {
        return questionService.getSampleAnswer(id)
                .<ResponseEntity<?>>map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.notFound().build());
    }
}
