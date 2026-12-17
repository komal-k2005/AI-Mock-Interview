package com.mockinterview.backend.config;

import com.google.auth.oauth2.GoogleCredentials;
import com.google.cloud.firestore.Firestore;
import com.google.firebase.FirebaseApp;
import com.google.firebase.FirebaseOptions;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.cloud.FirestoreClient;
import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.ClassPathResource;

import java.io.ByteArrayInputStream;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Base64;

@Configuration
public class FirebaseConfig {

    private static final Logger log = LoggerFactory.getLogger(FirebaseConfig.class);

    @Value("${firebase.config.file:firebase-service-account.json}")
    private String firebaseConfigPath;

    @Value("${GOOGLE_APPLICATION_CREDENTIALS:}")
    private String googleApplicationCredentials;

    private boolean firebaseInitialized = false;

    @PostConstruct
    public void initializeFirebase() {
        if (!FirebaseApp.getApps().isEmpty()) {
            firebaseInitialized = true;
            return;
        }

        try (InputStream credentialsStream = resolveCredentialsStream()) {
            if (credentialsStream == null) {
                log.info("Firebase service account not configured; running with local in-memory fallback.");
                firebaseInitialized = false;
                return;
            }

            GoogleCredentials credentials = GoogleCredentials.fromStream(credentialsStream);
            FirebaseOptions options = FirebaseOptions.builder()
                    .setCredentials(credentials)
                    .build();

            FirebaseApp.initializeApp(options);
            firebaseInitialized = true;
            log.info("Firebase Admin SDK & Firestore initialized successfully.");
        } catch (IOException | IllegalArgumentException e) {
            log.warn("Firebase initialization skipped ({}); running with local in-memory fallback.", e.getMessage());
            firebaseInitialized = false;
        }
    }

    private InputStream resolveCredentialsStream() throws IOException {
        String envCreds = (googleApplicationCredentials != null && !googleApplicationCredentials.isBlank())
                ? googleApplicationCredentials
                : System.getenv("GOOGLE_APPLICATION_CREDENTIALS");
        if (envCreds != null && !envCreds.isBlank()
                && !envCreds.equals("path/to/firebase-service-account.json")) {
            String trimmed = envCreds.trim();
            if (trimmed.startsWith("{")) {
                return new ByteArrayInputStream(trimmed.getBytes(StandardCharsets.UTF_8));
            }
            Path filePath = Path.of(trimmed);
            if (Files.isRegularFile(filePath)) {
                return new FileInputStream(filePath.toFile());
            }
            // Support base64-encoded service account JSON (used in production env templates)
            if (!trimmed.contains("/") && !trimmed.contains("\\") && trimmed.length() > 64) {
                byte[] decoded = Base64.getDecoder().decode(trimmed);
                return new ByteArrayInputStream(decoded);
            }
        }

        if (firebaseConfigPath != null && !firebaseConfigPath.isBlank()) {
            ClassPathResource resource = new ClassPathResource(firebaseConfigPath);
            if (resource.exists()) {
                return resource.getInputStream();
            }
        }

        return null;
    }

    @Bean
    public FirebaseAuth firebaseAuth() {
        if (firebaseInitialized && !FirebaseApp.getApps().isEmpty()) {
            return FirebaseAuth.getInstance();
        }
        return null;
    }

    @Bean
    public Firestore firestore() {
        if (firebaseInitialized && !FirebaseApp.getApps().isEmpty()) {
            return FirestoreClient.getFirestore();
        }
        return null;
    }
}
