package com.mockinterview.backend.repository;

import com.mockinterview.backend.entity.Question;
import org.springframework.stereotype.Repository;

import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

@Repository
public class QuestionRepository {

    private static final String COLLECTION = "questions";
    private final FirestoreStoreHelper store;

    public QuestionRepository(FirestoreStoreHelper store) {
        this.store = store;
    }

    public Optional<Question> findById(String id) {
        return store.findById(COLLECTION, id, Question.class);
    }

    public List<Question> findByInterviewId(String interviewId) {
        return store.findByField(
                        COLLECTION,
                        "interviewId",
                        interviewId,
                        Question.class,
                        q -> interviewId != null && interviewId.equals(q.getInterviewId())
                ).stream()
                .sorted(Comparator.comparingInt(q -> q.getQuestionNumber() == null ? 0 : q.getQuestionNumber()))
                .toList();
    }

    public Question save(Question question) {
        if (question.getId() == null || question.getId().isBlank()) {
            question.setId(UUID.randomUUID().toString());
        }
        return store.save(COLLECTION, question.getId(), question);
    }

    public List<Question> saveAll(List<Question> questions) {
        Map<String, Question> batch = new LinkedHashMap<>();
        for (Question q : questions) {
            if (q.getId() == null || q.getId().isBlank()) {
                q.setId(UUID.randomUUID().toString());
            }
            batch.put(q.getId(), q);
        }
        store.saveAll(COLLECTION, batch);
        return questions;
    }

    public void deleteByInterviewId(String interviewId) {
        for (Question q : findByInterviewId(interviewId)) {
            store.deleteById(COLLECTION, q.getId());
        }
    }
}
