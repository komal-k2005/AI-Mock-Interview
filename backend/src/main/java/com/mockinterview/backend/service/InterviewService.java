package com.mockinterview.backend.service;

import com.mockinterview.backend.dto.InterviewRequest;
import com.mockinterview.backend.dto.ProfileAnalysisRequest;
import com.mockinterview.backend.entity.Answer;
import com.mockinterview.backend.entity.Interview;
import com.mockinterview.backend.entity.Question;
import com.mockinterview.backend.repository.AnswerRepository;
import com.mockinterview.backend.repository.FirestoreStoreHelper;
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
public class InterviewService {

    private final InterviewRepository interviewRepository;
    private final QuestionRepository questionRepository;
    private final AnswerRepository answerRepository;
    private final InterviewAIService interviewAIService;
    private final ResumeAnalyzerService resumeAnalyzerService;
    private final FirestoreStoreHelper storeHelper;

    public InterviewService(
            InterviewRepository interviewRepository,
            QuestionRepository questionRepository,
            AnswerRepository answerRepository,
            InterviewAIService interviewAIService,
            ResumeAnalyzerService resumeAnalyzerService,
            FirestoreStoreHelper storeHelper
    ) {
        this.interviewRepository = interviewRepository;
        this.questionRepository = questionRepository;
        this.answerRepository = answerRepository;
        this.interviewAIService = interviewAIService;
        this.resumeAnalyzerService = resumeAnalyzerService;
        this.storeHelper = storeHelper;
    }

    public List<Interview> getAllInterviews(String userId) {
        return interviewRepository.findByUserId(userId);
    }

    public Map<String, Object> analyzeProfile(ProfileAnalysisRequest request) {
        ResumeAnalyzerService.ProfileAnalysis analysis = resumeAnalyzerService.analyze(
                request.getTargetRole(),
                request.getTargetCompany(),
                request.getExperienceLevel(),
                request.getResumeText(),
                request.getJobDescription()
        );
        Map<String, Object> response = new HashMap<>();
        response.put("matchScore", analysis.matchScore());
        response.put("resumeSkills", analysis.resumeSkills());
        response.put("jdSkills", analysis.jdSkills());
        response.put("matchedSkills", analysis.matchedSkills());
        response.put("gapSkills", analysis.gapSkills());
        response.put("resumeHighlights", analysis.resumeHighlights());
        response.put("focusAreas", analysis.focusAreas());
        response.put("resumeSummary", analysis.resumeSummary());
        return response;
    }

    public Interview createInterview(InterviewRequest request, String userId) {
        ResumeAnalyzerService.ProfileAnalysis analysis = resumeAnalyzerService.analyze(
                request.getTargetRole(),
                request.getTargetCompany(),
                request.getExperienceLevel(),
                request.getResumeText(),
                request.getJobDescription()
        );

        boolean hasResumeOrJd = (request.getResumeText() != null && !request.getResumeText().isBlank())
                || (request.getJobDescription() != null && !request.getJobDescription().isBlank());

        Interview interview = new Interview();
        interview.setId(UUID.randomUUID().toString());
        interview.setUserId(userId);
        interview.setTargetRole(defaultIfBlank(request.getTargetRole(), "Software Engineer"));
        interview.setTargetCompany(defaultIfBlank(request.getTargetCompany(), ""));
        interview.setExperienceLevel(defaultIfBlank(request.getExperienceLevel(), "Mid-Level"));
        interview.setInterviewType(defaultIfBlank(request.getInterviewType(), "Technical"));
        interview.setDifficulty(defaultIfBlank(request.getDifficulty(), "Medium"));
        interview.setNumberOfQuestions(request.getNumberOfQuestions() == null ? 5 : request.getNumberOfQuestions());
        interview.setStatus("IN_PROGRESS");

        interview.setTailoredWithResume(hasResumeOrJd);
        interview.setResumeFileName(request.getResumeFileName());
        interview.setResumeSummary(analysis.resumeSummary());
        interview.setJobDescription(resumeAnalyzerService.summarizeText(request.getJobDescription(), 1000));
        interview.setResumeMatchScore(analysis.matchScore());
        interview.setMatchedSkills(new ArrayList<>(analysis.matchedSkills()));
        interview.setGapSkills(new ArrayList<>(analysis.gapSkills()));
        if (request.getFocusAreas() != null && !request.getFocusAreas().isEmpty()) {
            interview.setFocusAreas(new ArrayList<>(request.getFocusAreas()));
        } else {
            interview.setFocusAreas(new ArrayList<>(analysis.focusAreas()));
        }
        interview.setCreatedAt(Instant.now().toString());

        interviewRepository.save(interview);

        List<Question> generatedQuestions = interviewAIService.generateQuestions(request, analysis);
        for (Question question : generatedQuestions) {
            question.setId(UUID.randomUUID().toString());
            question.setInterviewId(interview.getId());
        }
        questionRepository.saveAll(generatedQuestions);

        return interview;
    }

    public Optional<Map<String, Object>> getInterviewDetails(String id) {
        Optional<Interview> opt = interviewRepository.findById(id);
        if (opt.isEmpty()) {
            return Optional.empty();
        }
        Interview interview = opt.get();
        List<Question> questions = questionRepository.findByInterviewId(id);
        List<Answer> answers = answerRepository.findByInterviewId(id);

        if (!"COMPLETED".equals(interview.getStatus()) && !answers.isEmpty()) {
            refreshRunningScores(interview, questions, answers);
        }

        Map<String, Object> result = new HashMap<>();
        result.put("interview", interview);
        result.put("questions", questions);
        result.put("answers", answers);
        result.put("aiEnabled", interviewAIService.isAIEnabled());
        result.put("persistenceMode", storeHelper.getPersistenceMode());
        // Top-level fields for backward compatibility with Result.jsx callers
        result.put("id", interview.getId());
        result.put("targetRole", interview.getTargetRole());
        result.put("overallScore", interview.getOverallScore());
        result.put("technicalScore", interview.getTechnicalScore());
        result.put("communicationScore", interview.getCommunicationScore());
        result.put("relevanceScore", interview.getRelevanceScore());
        result.put("feedback", interview.getFeedback());
        result.put("strengths", interview.getStrengths());
        result.put("areasToImprove", interview.getAreasToImprove());
        return Optional.of(result);
    }

    public Map<String, Object> getInterviewQuestions(String id) {
        Map<String, Object> response = new HashMap<>();
        Interview interview = interviewRepository.findById(id).orElse(null);
        List<Question> interviewQuestions = questionRepository.findByInterviewId(id);
        List<Answer> answers = answerRepository.findByInterviewId(id);

        response.put("interviewId", id);
        response.put("interview", interview);
        response.put("questions", interviewQuestions);
        response.put("answers", answers);
        response.put("aiEnabled", interviewAIService.isAIEnabled());
        response.put("persistenceMode", storeHelper.getPersistenceMode());
        return response;
    }

    public Optional<Interview> completeInterview(String id) {
        Optional<Interview> opt = interviewRepository.findById(id);
        if (opt.isEmpty()) {
            return Optional.empty();
        }
        Interview interview = opt.get();
        List<Question> questions = questionRepository.findByInterviewId(id);
        List<Answer> answers = answerRepository.findByInterviewId(id);

        InterviewAIService.InterviewSummary summary = interviewAIService.generateInterviewSummary(interview, questions, answers);
        interview.setOverallScore(summary.overallScore());
        interview.setTechnicalScore(summary.technicalScore());
        interview.setCommunicationScore(summary.communicationScore());
        interview.setRelevanceScore(summary.relevanceScore());
        interview.setFeedback(summary.summary());
        interview.setStrengths(new ArrayList<>(summary.strengths()));
        interview.setAreasToImprove(new ArrayList<>(summary.areasToImprove()));
        interview.setStatus("COMPLETED");
        interview.setCompletedAt(Instant.now().toString());

        return Optional.of(interviewRepository.save(interview));
    }

    public void deleteInterview(String id) {
        answerRepository.deleteByInterviewId(id);
        questionRepository.deleteByInterviewId(id);
        interviewRepository.deleteById(id);
    }

    private void refreshRunningScores(Interview interview, List<Question> questions, List<Answer> answers) {
        InterviewAIService.InterviewSummary summary = interviewAIService.generateInterviewSummary(interview, questions, answers);
        interview.setOverallScore(summary.overallScore());
        interview.setTechnicalScore(summary.technicalScore());
        interview.setCommunicationScore(summary.communicationScore());
        interview.setRelevanceScore(summary.relevanceScore());
        interview.setFeedback(summary.summary());
        interview.setStrengths(new ArrayList<>(summary.strengths()));
        interview.setAreasToImprove(new ArrayList<>(summary.areasToImprove()));
    }

    private String defaultIfBlank(String value, String fallback) {
        return value == null || value.isBlank() ? fallback : value.trim();
    }
}
