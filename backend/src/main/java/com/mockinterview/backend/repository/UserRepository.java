package com.mockinterview.backend.repository;

import com.mockinterview.backend.entity.User;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public class UserRepository {

    private static final String COLLECTION = "users";
    private final FirestoreStoreHelper store;

    public UserRepository(FirestoreStoreHelper store) {
        this.store = store;
    }

    public Optional<User> findById(String id) {
        return store.findById(COLLECTION, id, User.class);
    }

    public Optional<User> findByEmail(String email) {
        if (email == null) {
            return Optional.empty();
        }
        List<User> matches = store.findByField(
                COLLECTION,
                "email",
                email,
                User.class,
                u -> email.equalsIgnoreCase(u.getEmail())
        );
        return matches.isEmpty() ? Optional.empty() : Optional.of(matches.get(0));
    }

    public boolean existsByEmail(String email) {
        return findByEmail(email).isPresent();
    }

    public User save(User user) {
        if (user.getId() == null || user.getId().isBlank()) {
            user.setId(user.getFirebaseUid() != null && !user.getFirebaseUid().isBlank()
                    ? user.getFirebaseUid()
                    : UUID.randomUUID().toString());
        }
        return store.save(COLLECTION, user.getId(), user);
    }
}
