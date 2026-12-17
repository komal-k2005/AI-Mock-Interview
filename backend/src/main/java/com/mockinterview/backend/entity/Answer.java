package com.mockinterview.backend.entity;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.ArrayList;
import java.util.List;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class Answer {
    private String id;
    private String interviewId;
    private String questionId;
    private Integer questionNumber;
    private String questionText;
    private String answerText;
    private Integer timeSpentSeconds = 0;

    private Integer score = 0;
    private Integer technicalScore = 0;
    private Integer communicationScore = 0;
    private Integer relevanceScore = 0;
    private String feedback;
    private String assessment;
    private List<String> matchedKeywords = new ArrayList<>();
    private List<String> missedKeywords = new ArrayList<>();
    private String submittedAt;
}
