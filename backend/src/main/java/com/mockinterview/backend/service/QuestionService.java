package com.mockinterview.backend.service;

import com.mockinterview.backend.dto.AnswerRequest;
import com.mockinterview.backend.entity.Answer;
import com.mockinterview.backend.entity.Interview;
import com.mockinterview.backend.entity.Question;
import com.mockinterview.backend.repository.AnswerRepository;
import com.mockinterview.backend.repository.InterviewRepository;
import com.mockinterview.backend.repository.QuestionRepository;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

@Service
public class QuestionService {

    private final QuestionRepository questionRepository;
    private final InterviewRepository interviewRepository;
    private final AnswerRepository answerRepository;
    private final InterviewAIService interviewAIService;

    public QuestionService(
            QuestionRepository questionRepository,
            InterviewRepository interviewRepository,
            AnswerRepository answerRepository,
            InterviewAIService interviewAIService
    ) {
        this.questionRepository = questionRepository;
        this.interviewRepository = interviewRepository;
        this.answerRepository = answerRepository;
        this.interviewAIService = interviewAIService;
    }

    public Map<String, Object> submitAnswer(String questionId, AnswerRequest request) {
        Question question = questionRepository.findById(questionId).orElse(null);
        Interview interview = (question != null && question.getInterviewId() != null)
                ? interviewRepository.findById(question.getInterviewId()).orElse(null)
                : null;

        int timeSpent = request.getTimeSpentSeconds() == null ? 0 : Math.max(0, request.getTimeSpentSeconds());
        InterviewAIService.AnswerEvaluation evaluation = interviewAIService.evaluateAnswer(
                question,
                interview,
                request.getAnswerText(),
                timeSpent
        );

        Answer answer = answerRepository.findLatestByQuestionId(questionId).orElseGet(Answer::new);
        if (answer.getId() == null) {
            answer.setId(UUID.randomUUID().toString());
        }
        answer.setQuestionId(questionId);
        if (question != null) {
            answer.setInterviewId(question.getInterviewId());
            answer.setQuestionNumber(question.getQuestionNumber());
            answer.setQuestionText(question.getQuestionText());
            question.setAnswered(true);
            questionRepository.save(question);
        }
        answer.setAnswerText(request.getAnswerText());
        answer.setTimeSpentSeconds(timeSpent);
        answer.setScore(evaluation.score());
        answer.setTechnicalScore(evaluation.technicalScore());
        answer.setCommunicationScore(evaluation.communicationScore());
        answer.setRelevanceScore(evaluation.relevanceScore());
        answer.setFeedback(evaluation.feedback());
        answer.setAssessment(evaluation.assessment());
        answer.setMatchedKeywords(new ArrayList<>(evaluation.matchedKeywords()));
        answer.setMissedKeywords(new ArrayList<>(evaluation.missedKeywords()));
        answer.setSubmittedAt(Instant.now().toString());
        answerRepository.save(answer);

        if (interview != null) {
            List<Question> allQuestions = questionRepository.findByInterviewId(interview.getId());
            List<Answer> allAnswers = answerRepository.findByInterviewId(interview.getId());
            InterviewAIService.InterviewSummary summary = interviewAIService.generateInterviewSummary(
                    interview, allQuestions, allAnswers);
            interview.setOverallScore(summary.overallScore());
            interview.setTechnicalScore(summary.technicalScore());
            interview.setCommunicationScore(summary.communicationScore());
            interview.setRelevanceScore(summary.relevanceScore());
            interview.setFeedback(summary.summary());
            interview.setStrengths(new ArrayList<>(summary.strengths()));
            interview.setAreasToImprove(new ArrayList<>(summary.areasToImprove()));
            if (allAnswers.size() >= allQuestions.size() && !allQuestions.isEmpty()) {
                interview.setStatus("COMPLETED");
                interview.setCompletedAt(Instant.now().toString());
            }
            interviewRepository.save(interview);
        }

        Map<String, Object> response = new HashMap<>();
        response.put("questionId", questionId);
        response.put("answerId", answer.getId());
        response.put("answerText", answer.getAnswerText());
        response.put("score", evaluation.score());
        response.put("technicalScore", evaluation.technicalScore());
        response.put("communicationScore", evaluation.communicationScore());
        response.put("relevanceScore", evaluation.relevanceScore());
        response.put("feedback", evaluation.feedback());
        response.put("assessment", evaluation.assessment());
        response.put("matchedKeywords", evaluation.matchedKeywords());
        response.put("missedKeywords", evaluation.missedKeywords());
        response.put("message", "Answer evaluated and saved");
        response.put("aiEnabled", interviewAIService.isAIEnabled());
        return response;
    }

    public Optional<Map<String, Object>> getHint(String questionId) {
        return questionRepository.findById(questionId).map(q -> {
            Map<String, Object> hint = new HashMap<>();
            hint.put("questionId", q.getId());
            hint.put("hint", q.getHint() != null && !q.getHint().isBlank()
                    ? q.getHint()
                    : "Structure your response clearly with context, concrete technical decisions, and measurable results.");
            hint.put("focusSource", q.getFocusSource());
            hint.put("targetSkills", q.getTargetSkills());
            hint.put("expectedPoints", q.getExpectedPoints());
            return hint;
        });
    }

    public Optional<Map<String, Object>> getSampleAnswer(String questionId) {
        return questionRepository.findById(questionId).map(q -> {
            Map<String, Object> result = new HashMap<>();
            result.put("questionId", q.getId());
            result.put("category", q.getCategory());
            result.put("difficulty", q.getDifficulty());
            result.put("sampleAnswer", q.getSampleAnswer() != null && !q.getSampleAnswer().isBlank()
                    ? q.getSampleAnswer()
                    : "Begin with a direct summary, walk through your concrete actions or architectural choices using a real project example, and finish with a measurable result.");
            result.put("expectedPoints", q.getExpectedPoints());
            return result;
        });
    }
}
