package com.mockinterview.backend.service;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseAuthException;
import com.google.firebase.auth.FirebaseToken;
import com.google.firebase.auth.UserRecord;
import com.mockinterview.backend.dto.GoogleAuthRequest;
import com.mockinterview.backend.dto.LoginRequest;
import com.mockinterview.backend.dto.RegisterRequest;
import com.mockinterview.backend.entity.User;
import com.mockinterview.backend.repository.UserRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.HashMap;
import java.util.Map;

@Service
public class AuthService {

    @Autowired(required = false)
    private FirebaseAuth firebaseAuth;

    @Autowired
    private UserRepository userRepository;

    public Map<String, Object> register(RegisterRequest request) {
        Map<String, Object> response = new HashMap<>();

        try {
            if (firebaseAuth != null) {
                UserRecord.CreateRequest createRequest = new UserRecord.CreateRequest()
                        .setEmail(request.getEmail())
                        .setPassword(request.getPassword())
                        .setDisplayName(request.getName())
                        .setEmailVerified(false);

                UserRecord userRecord = firebaseAuth.createUser(createRequest);
                String verificationLink = firebaseAuth.generateEmailVerificationLink(request.getEmail());

                upsertUser(userRecord.getUid(), request.getEmail(), request.getName(), false, "LOCAL");

                response.put("message", "User registered successfully. Please verify your email.");
                response.put("email", request.getEmail());
                response.put("name", request.getName());
                response.put("verificationLink", verificationLink);
                response.put("firebaseUid", userRecord.getUid());
            } else {
                User saved = upsertUser(null, request.getEmail(), request.getName(), true, "LOCAL");
                response.put("message", "User registered successfully (development mode)");
                response.put("email", saved.getEmail());
                response.put("name", saved.getName());
                response.put("userId", saved.getId());
                response.put("note", "Email verification not required in development mode");
            }
        } catch (FirebaseAuthException e) {
            response.put("error", "Registration failed: " + e.getMessage());
        }

        return response;
    }

    public Map<String, Object> login(LoginRequest request) {
        Map<String, Object> response = new HashMap<>();

        try {
            if (firebaseAuth != null) {
                response.put("message", "Please use Firebase Client SDK for authentication");
                response.put("note", "Backend validates Firebase tokens");
            } else {
                User user = userRepository.findByEmail(request.getEmail())
                        .orElseGet(() -> upsertUser(null, request.getEmail(), request.getEmail().split("@")[0], true, "LOCAL"));
                response.put("message", "Login successful (development mode)");
                response.put("token", "dummy-jwt-token");
                response.put("userId", user.getId());
                response.put("email", user.getEmail());
                response.put("name", user.getName());
            }
        } catch (Exception e) {
            response.put("error", "Login failed: " + e.getMessage());
        }

        return response;
    }

    public Map<String, Object> googleAuth(GoogleAuthRequest request) {
        Map<String, Object> response = new HashMap<>();

        try {
            if (firebaseAuth != null) {
                FirebaseToken decodedToken = firebaseAuth.verifyIdToken(request.getIdToken());
                String uid = decodedToken.getUid();
                String email = decodedToken.getEmail();
                String name = decodedToken.getName();
                boolean emailVerified = decodedToken.isEmailVerified();

                User saved = upsertUser(uid, email, name, emailVerified, "GOOGLE");

                response.put("message", "Google authentication successful");
                response.put("token", request.getIdToken());
                response.put("userId", saved.getId());
                response.put("email", email);
                response.put("name", name);
                response.put("firebaseUid", uid);
                response.put("emailVerified", emailVerified);
                response.put("authProvider", "GOOGLE");
            } else {
                response.put("error", "Firebase not configured");
            }
        } catch (FirebaseAuthException e) {
            response.put("error", "Google authentication failed: " + e.getMessage());
        }

        return response;
    }

    public Map<String, Object> verifyEmail(String email) {
        Map<String, Object> response = new HashMap<>();

        try {
            if (firebaseAuth != null) {
                UserRecord userRecord = firebaseAuth.getUserByEmail(email);
                if (userRecord != null) {
                    response.put("emailVerified", userRecord.isEmailVerified());
                    response.put("message", "Email verification status retrieved");
                } else {
                    response.put("error", "User not found");
                }
            } else {
                response.put("error", "Firebase not configured");
            }
        } catch (FirebaseAuthException e) {
            response.put("error", "Failed to verify email: " + e.getMessage());
        }

        return response;
    }

    private User upsertUser(String firebaseUid, String email, String name, boolean emailVerified, String provider) {
        User user = userRepository.findByEmail(email).orElseGet(User::new);
        if (firebaseUid != null && !firebaseUid.isBlank()) {
            user.setId(firebaseUid);
            user.setFirebaseUid(firebaseUid);
        }
        user.setEmail(email);
        if (name != null && !name.isBlank()) {
            user.setName(name);
        }
        user.setEmailVerified(emailVerified);
        user.setAuthProvider(provider);
        if (user.getCreatedAt() == null) {
            user.setCreatedAt(Instant.now().toString());
        }
        return userRepository.save(user);
    }
}
