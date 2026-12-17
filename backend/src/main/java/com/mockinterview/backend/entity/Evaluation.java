package com.mockinterview.backend.entity;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.ArrayList;
import java.util.List;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class Evaluation {
    private String id;
    private String interviewId;
    private Integer overallScore;
    private Integer technicalScore;
    private Integer communicationScore;
    private Integer relevanceScore;
    private String feedback;
    private List<String> strengths = new ArrayList<>();
    private List<String> areasToImprove = new ArrayList<>();
}
