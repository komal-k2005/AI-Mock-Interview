package com.mockinterview.backend.repository;

import com.mockinterview.backend.entity.Answer;
import org.springframework.stereotype.Repository;

import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public class AnswerRepository {

    private static final String COLLECTION = "answers";
    private final FirestoreStoreHelper store;

    public AnswerRepository(FirestoreStoreHelper store) {
        this.store = store;
    }

    public List<Answer> findByQuestionId(String questionId) {
        return store.findByField(
                COLLECTION,
                "questionId",
                questionId,
                Answer.class,
                a -> questionId != null && questionId.equals(a.getQuestionId())
        );
    }

    public Optional<Answer> findLatestByQuestionId(String questionId) {
        return findByQuestionId(questionId).stream()
                .max(Comparator.comparing(a -> a.getSubmittedAt() == null ? "" : a.getSubmittedAt()));
    }

    public List<Answer> findByInterviewId(String interviewId) {
        return store.findByField(
                        COLLECTION,
                        "interviewId",
                        interviewId,
                        Answer.class,
                        a -> interviewId != null && interviewId.equals(a.getInterviewId())
                ).stream()
                .sorted(Comparator.comparingInt(a -> a.getQuestionNumber() == null ? 0 : a.getQuestionNumber()))
                .toList();
    }

    public Answer save(Answer answer) {
        if (answer.getId() == null || answer.getId().isBlank()) {
            answer.setId(UUID.randomUUID().toString());
        }
        return store.save(COLLECTION, answer.getId(), answer);
    }

    public void deleteByInterviewId(String interviewId) {
        for (Answer a : findByInterviewId(interviewId)) {
            store.deleteById(COLLECTION, a.getId());
        }
    }
}
