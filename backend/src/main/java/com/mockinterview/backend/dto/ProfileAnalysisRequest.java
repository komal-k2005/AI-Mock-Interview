package com.mockinterview.backend.dto;

import lombok.Data;

@Data
public class ProfileAnalysisRequest {
    private String targetRole;
    private String targetCompany;
    private String experienceLevel;
    private String resumeText;
    private String jobDescription;
}
