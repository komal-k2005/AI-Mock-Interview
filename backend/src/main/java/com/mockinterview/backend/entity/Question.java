package com.mockinterview.backend.entity;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.ArrayList;
import java.util.List;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class Question {
    private String id;
    private String interviewId;
    private Integer questionNumber;
    private String questionText;
    private String category;
    private String difficulty;
    private String focusSource = "Core Role";
    private List<String> targetSkills = new ArrayList<>();
    private String hint;
    private String sampleAnswer;
    private List<String> expectedPoints = new ArrayList<>();
    private Boolean answered = false;
}
