package com.mockinterview.backend.service;

import com.mockinterview.backend.entity.Interview;
import com.mockinterview.backend.repository.FirestoreStoreHelper;
import com.mockinterview.backend.repository.InterviewRepository;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class DashboardService {

    private final InterviewRepository interviewRepository;
    private final InterviewAIService interviewAIService;
    private final FirestoreStoreHelper storeHelper;

    public DashboardService(
            InterviewRepository interviewRepository,
            InterviewAIService interviewAIService,
            FirestoreStoreHelper storeHelper
    ) {
        this.interviewRepository = interviewRepository;
        this.interviewAIService = interviewAIService;
        this.storeHelper = storeHelper;
    }

    public Map<String, Object> getDashboardData(String userId) {
        List<Interview> userInterviews = interviewRepository.findByUserId(userId);
        List<Interview> completed = userInterviews.stream()
                .filter(i -> "COMPLETED".equalsIgnoreCase(i.getStatus()))
                .toList();
        List<Interview> scored = userInterviews.stream()
                .filter(i -> i.getOverallScore() != null && i.getOverallScore() > 0)
                .toList();

        int avgScore = scored.isEmpty()
                ? 0
                : (int) Math.round(scored.stream().mapToInt(Interview::getOverallScore).average().orElse(0));
        int bestScore = scored.stream()
                .mapToInt(Interview::getOverallScore)
                .max()
                .orElse(0);
        long tailoredCount = userInterviews.stream()
                .filter(i -> Boolean.TRUE.equals(i.getTailoredWithResume()))
                .count();

        Map<String, Integer> matchedFreq = new LinkedHashMap<>();
        Map<String, Integer> gapFreq = new LinkedHashMap<>();
        for (Interview interview : userInterviews) {
            if (interview.getMatchedSkills() != null) {
                for (String s : interview.getMatchedSkills()) {
                    matchedFreq.merge(s, 1, Integer::sum);
                }
            }
            if (interview.getGapSkills() != null) {
                for (String s : interview.getGapSkills()) {
                    gapFreq.merge(s, 1, Integer::sum);
                }
            }
        }

        List<Map<String, Object>> recentInterviews = new ArrayList<>();
        for (Interview interview : userInterviews.stream().limit(10).toList()) {
            Map<String, Object> item = new HashMap<>();
            item.put("id", interview.getId());
            item.put("role", interview.getTargetRole());
            item.put("company", interview.getTargetCompany());
            item.put("interviewType", interview.getInterviewType());
            item.put("difficulty", interview.getDifficulty());
            item.put("status", interview.getStatus());
            item.put("date", interview.getCreatedAt() != null && interview.getCreatedAt().length() >= 10
                    ? interview.getCreatedAt().substring(0, 10)
                    : "");
            item.put("score", interview.getOverallScore() == null ? 0 : interview.getOverallScore());
            item.put("resumeMatchScore", interview.getResumeMatchScore() == null ? 0 : interview.getResumeMatchScore());
            item.put("tailoredWithResume", Boolean.TRUE.equals(interview.getTailoredWithResume()));
            recentInterviews.add(item);
        }

        List<Map<String, Object>> scoreTrend = scored.stream()
                .sorted(Comparator.comparing(i -> i.getCreatedAt() == null ? "" : i.getCreatedAt()))
                .limit(8)
                .map(i -> {
                    Map<String, Object> point = new HashMap<>();
                    point.put("id", i.getId());
                    point.put("label", i.getTargetRole());
                    point.put("score", i.getOverallScore());
                    return point;
                })
                .toList();

        Map<String, Object> response = new HashMap<>();
        response.put("totalInterviews", userInterviews.size());
        response.put("completedInterviews", completed.size());
        response.put("inProgressInterviews", userInterviews.size() - completed.size());
        response.put("averageScore", avgScore);
        response.put("bestScore", bestScore);
        response.put("resumeTailoredCount", tailoredCount);
        response.put("topMatchedSkills", topEntries(matchedFreq, 6));
        response.put("topGapSkills", topEntries(gapFreq, 6));
        response.put("scoreTrend", scoreTrend);
        response.put("recentInterviews", recentInterviews);
        response.put("aiEnabled", interviewAIService.isAIEnabled());
        response.put("persistenceMode", storeHelper.getPersistenceMode());
        return response;
    }

    private List<String> topEntries(Map<String, Integer> freq, int limit) {
        return freq.entrySet().stream()
                .sorted(Map.Entry.<String, Integer>comparingByValue().reversed())
                .limit(limit)
                .map(Map.Entry::getKey)
                .toList();
    }
}
