package com.mockinterview.backend.repository;

import com.google.cloud.firestore.DocumentSnapshot;
import com.google.cloud.firestore.Firestore;
import com.google.cloud.firestore.QueryDocumentSnapshot;
import com.google.cloud.firestore.QuerySnapshot;
import com.google.cloud.firestore.WriteBatch;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.function.Predicate;

/**
 * Shared persistence helper that uses Cloud Firestore when configured
 * and transparently falls back to a thread-safe in-memory store otherwise.
 */
@Component
public class FirestoreStoreHelper {

    private static final Logger log = LoggerFactory.getLogger(FirestoreStoreHelper.class);
    private static final long FIRESTORE_TIMEOUT_SECONDS = 4L;

    @Autowired(required = false)
    private Firestore firestore;

    private final Map<String, Map<String, Object>> fallbackCollections = new ConcurrentHashMap<>();

    public boolean isFirestoreEnabled() {
        return firestore != null;
    }

    public String getPersistenceMode() {
        return isFirestoreEnabled() ? "firestore" : "in-memory";
    }

    private Map<String, Object> localCollection(String collection) {
        return fallbackCollections.computeIfAbsent(collection, k -> new ConcurrentHashMap<>());
    }

    public <T> T save(String collection, String id, T entity) {
        localCollection(collection).put(id, entity);
        if (firestore != null) {
            try {
                firestore.collection(collection).document(id).set(entity)
                        .get(FIRESTORE_TIMEOUT_SECONDS, TimeUnit.SECONDS);
            } catch (Exception e) {
                log.warn("Firestore save failed for {}/{} ({}); kept in memory.", collection, id, e.getMessage());
            }
        }
        return entity;
    }

    public <T> void saveAll(String collection, Map<String, T> entities) {
        if (entities == null || entities.isEmpty()) {
            return;
        }
        Map<String, Object> local = localCollection(collection);
        local.putAll(entities);
        if (firestore != null) {
            try {
                WriteBatch batch = firestore.batch();
                for (Map.Entry<String, T> entry : entities.entrySet()) {
                    batch.set(firestore.collection(collection).document(entry.getKey()), entry.getValue());
                }
                batch.commit().get(FIRESTORE_TIMEOUT_SECONDS + 2, TimeUnit.SECONDS);
            } catch (Exception e) {
                log.warn("Firestore batch save failed for {} ({}); kept in memory.", collection, e.getMessage());
            }
        }
    }

    public <T> Optional<T> findById(String collection, String id, Class<T> clazz) {
        if (id == null) {
            return Optional.empty();
        }
        if (firestore != null) {
            try {
                DocumentSnapshot snapshot = firestore.collection(collection).document(id).get()
                        .get(FIRESTORE_TIMEOUT_SECONDS, TimeUnit.SECONDS);
                if (snapshot.exists()) {
                    T obj = snapshot.toObject(clazz);
                    if (obj != null) {
                        localCollection(collection).put(id, obj);
                        return Optional.of(obj);
                    }
                }
            } catch (Exception e) {
                log.warn("Firestore findById failed for {}/{} ({}); checking memory.", collection, id, e.getMessage());
            }
        }
        Object local = localCollection(collection).get(id);
        return clazz.isInstance(local) ? Optional.of(clazz.cast(local)) : Optional.empty();
    }

    public <T> List<T> findByField(String collection, String field, Object value, Class<T> clazz, Predicate<T> localFilter) {
        if (firestore != null && value != null) {
            try {
                QuerySnapshot snapshot = firestore.collection(collection).whereEqualTo(field, value).get()
                        .get(FIRESTORE_TIMEOUT_SECONDS, TimeUnit.SECONDS);
                List<T> results = new ArrayList<>();
                for (QueryDocumentSnapshot doc : snapshot.getDocuments()) {
                    T obj = doc.toObject(clazz);
                    if (obj != null) {
                        results.add(obj);
                    }
                }
                return results;
            } catch (Exception e) {
                log.warn("Firestore query failed for {}.{} ({}); checking memory.", collection, field, e.getMessage());
            }
        }
        List<T> results = new ArrayList<>();
        for (Object item : localCollection(collection).values()) {
            if (clazz.isInstance(item)) {
                T typed = clazz.cast(item);
                if (localFilter == null || localFilter.test(typed)) {
                    results.add(typed);
                }
            }
        }
        return results;
    }

    public <T> List<T> findAll(String collection, Class<T> clazz) {
        if (firestore != null) {
            try {
                QuerySnapshot snapshot = firestore.collection(collection).get()
                        .get(FIRESTORE_TIMEOUT_SECONDS, TimeUnit.SECONDS);
                List<T> results = new ArrayList<>();
                for (QueryDocumentSnapshot doc : snapshot.getDocuments()) {
                    T obj = doc.toObject(clazz);
                    if (obj != null) {
                        results.add(obj);
                    }
                }
                return results;
            } catch (Exception e) {
                log.warn("Firestore findAll failed for {} ({}); checking memory.", collection, e.getMessage());
            }
        }
        List<T> results = new ArrayList<>();
        for (Object item : localCollection(collection).values()) {
            if (clazz.isInstance(item)) {
                results.add(clazz.cast(item));
            }
        }
        return results;
    }

    public void deleteById(String collection, String id) {
        if (id == null) {
            return;
        }
        localCollection(collection).remove(id);
        if (firestore != null) {
            try {
                firestore.collection(collection).document(id).delete()
                        .get(FIRESTORE_TIMEOUT_SECONDS, TimeUnit.SECONDS);
            } catch (Exception e) {
                log.warn("Firestore delete failed for {}/{} ({}).", collection, id, e.getMessage());
            }
        }
    }
}
