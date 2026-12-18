package com.mockinterview.backend;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
class InterviewFlowIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void fullTailoredInterviewLifecycleWorksEndToEnd() throws Exception {
        String userId = "test-candidate-1";

        // 1. Analyze resume vs JD
        String analysisPayload = objectMapper.writeValueAsString(Map.of(
                "targetRole", "Backend Engineer",
                "targetCompany", "CloudScale",
                "experienceLevel", "Senior",
                "resumeText", "Java Spring Boot PostgreSQL Docker",
                "jobDescription", "Java Spring Boot Kubernetes Kafka"
        ));

        mockMvc.perform(post("/api/interviews/analyze-profile")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(analysisPayload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.matchedSkills").isArray())
                .andExpect(jsonPath("$.gapSkills").isArray());

        // 2. Create tailored interview
        String createPayload = objectMapper.writeValueAsString(Map.of(
                "targetRole", "Backend Engineer",
                "targetCompany", "CloudScale",
                "experienceLevel", "Senior",
                "interviewType", "Mixed",
                "difficulty", "Medium",
                "numberOfQuestions", 3,
                "resumeText", "Java Spring Boot PostgreSQL Docker",
                "jobDescription", "Java Spring Boot Kubernetes Kafka"
        ));

        MvcResult createResult = mockMvc.perform(post("/api/interviews")
                        .header("X-User-Id", userId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createPayload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").isNotEmpty())
                .andExpect(jsonPath("$.tailoredWithResume").value(true))
                .andReturn();

        Map<String, Object> createdInterview = objectMapper.readValue(
                createResult.getResponse().getContentAsString(), new TypeReference<>() {});
        String interviewId = (String) createdInterview.get("id");

        // 3. Fetch questions
        MvcResult questionsResult = mockMvc.perform(get("/api/interviews/{id}/questions", interviewId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.questions.length()").value(3))
                .andReturn();

        Map<String, Object> qResponse = objectMapper.readValue(
                questionsResult.getResponse().getContentAsString(), new TypeReference<>() {});
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> questions = (List<Map<String, Object>>) qResponse.get("questions");
        String firstQuestionId = (String) questions.get(0).get("id");

        // 4. Fetch tailored hint and sample ideal answer
        mockMvc.perform(get("/api/questions/{id}/hint", firstQuestionId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.hint").isNotEmpty());

        mockMvc.perform(get("/api/questions/{id}/sample-answer", firstQuestionId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sampleAnswer").isNotEmpty());

        // 5. Submit answer
        String answerPayload = objectMapper.writeValueAsString(Map.of(
                "answerText", "In my previous Java Spring Boot service, we reduced p99 latency by 40% using Redis caching, database indexing, and circuit breakers for resilience.",
                "timeSpentSeconds", 45
        ));

        mockMvc.perform(post("/api/questions/{id}/answer", firstQuestionId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(answerPayload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.score").isNumber())
                .andExpect(jsonPath("$.technicalScore").isNumber())
                .andExpect(jsonPath("$.communicationScore").isNumber())
                .andExpect(jsonPath("$.relevanceScore").isNumber());

        // 6. Complete interview
        mockMvc.perform(post("/api/interviews/{id}/complete", interviewId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("COMPLETED"))
                .andExpect(jsonPath("$.overallScore").isNumber());

        // 7. Verify dashboard reflects the completed interview
        mockMvc.perform(get("/api/dashboard")
                        .header("X-User-Id", userId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalInterviews").value(1))
                .andExpect(jsonPath("$.completedInterviews").value(1));

        // 8. Clean up interview
        mockMvc.perform(delete("/api/interviews/{id}", interviewId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.deleted").value(true));
    }

    @Test
    void progressiveTechnicalAndHrGeneratesOrderedDifficultiesAndSampleAnswers() throws Exception {
        String createPayload = objectMapper.writeValueAsString(Map.of(
                "targetRole", "Python Developer",
                "targetCompany", "Startup",
                "experienceLevel", "Mid-Level",
                "interviewType", "Technical + HR",
                "difficulty", "Progressive",
                "numberOfQuestions", 6,
                "resumeText", "Python FastAPI PostgreSQL Docker"
        ));

        MvcResult createResult = mockMvc.perform(post("/api/interviews")
                        .header("X-User-Id", "progressive-user")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createPayload))
                .andExpect(status().isOk())
                .andReturn();

        Map<String, Object> created = objectMapper.readValue(
                createResult.getResponse().getContentAsString(), new TypeReference<>() {});
        String interviewId = (String) created.get("id");

        MvcResult qResult = mockMvc.perform(get("/api/interviews/{id}/questions", interviewId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.questions.length()").value(6))
                .andReturn();

        Map<String, Object> qResponse = objectMapper.readValue(
                qResult.getResponse().getContentAsString(), new TypeReference<>() {});
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> questions = (List<Map<String, Object>>) qResponse.get("questions");

        assertEquals("Easy", questions.get(0).get("difficulty"));
        assertEquals("Hard", questions.get(5).get("difficulty"));
        assertTrue(questions.stream().anyMatch(q -> String.valueOf(q.get("category")).contains("HR")));
        assertTrue(questions.stream().allMatch(q -> {
            Object sample = q.get("sampleAnswer");
            return sample != null && !String.valueOf(sample).isBlank();
        }));

        mockMvc.perform(delete("/api/interviews/{id}", interviewId))
                .andExpect(status().isOk());
    }
}
