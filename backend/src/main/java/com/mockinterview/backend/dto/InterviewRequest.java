package com.mockinterview.backend.dto;

import lombok.Data;

import java.util.List;

@Data
public class InterviewRequest {
    private String targetRole;
    private String targetCompany;
    private String experienceLevel;
    private String interviewType;
    private String difficulty;
    private Integer numberOfQuestions;
    private String resumeText;
    private String jobDescription;
    private String resumeFileName;
    private List<String> focusAreas;
}
