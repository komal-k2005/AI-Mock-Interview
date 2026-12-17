package com.mockinterview.backend.entity;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.ArrayList;
import java.util.List;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class Interview {
    private String id;
    private String userId;
    private String targetRole;
    private String targetCompany;
    private String experienceLevel = "Mid-Level";
    private String interviewType = "Technical";
    private String difficulty = "Medium";
    private Integer numberOfQuestions = 5;
    private String status = "IN_PROGRESS";

    private Boolean tailoredWithResume = false;
    private String resumeFileName;
    private String resumeSummary;
    private String jobDescription;
    private Integer resumeMatchScore = 0;
    private List<String> matchedSkills = new ArrayList<>();
    private List<String> gapSkills = new ArrayList<>();
    private List<String> focusAreas = new ArrayList<>();

    private Integer overallScore = 0;
    private Integer technicalScore = 0;
    private Integer communicationScore = 0;
    private Integer relevanceScore = 0;
    private String feedback;
    private List<String> strengths = new ArrayList<>();
    private List<String> areasToImprove = new ArrayList<>();

    private String createdAt;
    private String completedAt;
}
