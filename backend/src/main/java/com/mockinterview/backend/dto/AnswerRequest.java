package com.mockinterview.backend.dto;

import lombok.Data;

@Data
public class AnswerRequest {
    private String answerText;
    private Integer timeSpentSeconds;
}
