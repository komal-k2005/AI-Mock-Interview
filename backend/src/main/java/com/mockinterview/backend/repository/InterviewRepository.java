package com.mockinterview.backend.repository;

import com.mockinterview.backend.entity.Interview;
import org.springframework.stereotype.Repository;

import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public class InterviewRepository {

    private static final String COLLECTION = "interviews";
    private final FirestoreStoreHelper store;

    public InterviewRepository(FirestoreStoreHelper store) {
        this.store = store;
    }

    public List<Interview> findAll() {
        return sortNewestFirst(store.findAll(COLLECTION, Interview.class));
    }

    public List<Interview> findByUserId(String userId) {
        if (userId == null || userId.isBlank()) {
            return findAll();
        }
        List<Interview> results = store.findByField(
                COLLECTION,
                "userId",
                userId,
                Interview.class,
                i -> userId.equals(i.getUserId())
        );
        return sortNewestFirst(results);
    }

    public Optional<Interview> findById(String id) {
        return store.findById(COLLECTION, id, Interview.class);
    }

    public Interview save(Interview interview) {
        if (interview.getId() == null || interview.getId().isBlank()) {
            interview.setId(UUID.randomUUID().toString());
        }
        return store.save(COLLECTION, interview.getId(), interview);
    }

    public void deleteById(String id) {
        store.deleteById(COLLECTION, id);
    }

    private List<Interview> sortNewestFirst(List<Interview> list) {
        return list.stream()
                .sorted(Comparator.comparing(
                        i -> i.getCreatedAt() == null ? "" : i.getCreatedAt(),
                        Comparator.reverseOrder()
                ))
                .toList();
    }
}
