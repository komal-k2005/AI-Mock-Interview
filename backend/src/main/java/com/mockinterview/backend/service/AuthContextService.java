package com.mockinterview.backend.service;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseToken;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

/**
 * Resolves the active user identifier from Firebase ID tokens when configured,
 * or falls back cleanly to request headers / guest identity in development mode.
 */
@Service
public class AuthContextService {

    private static final Logger log = LoggerFactory.getLogger(AuthContextService.class);
    public static final String DEFAULT_USER_ID = "guest";

    @Autowired(required = false)
    private FirebaseAuth firebaseAuth;

    public String resolveUserId(HttpServletRequest request) {
        if (request == null) {
            return DEFAULT_USER_ID;
        }

        String authHeader = request.getHeader("Authorization");
        if (authHeader != null && authHeader.startsWith("Bearer ")) {
            String token = authHeader.substring(7).trim();
            if (!token.isEmpty() && !"dummy-jwt-token".equals(token) && firebaseAuth != null) {
                try {
                    FirebaseToken decoded = firebaseAuth.verifyIdToken(token);
                    if (decoded.getUid() != null && !decoded.getUid().isBlank()) {
                        return decoded.getUid();
                    }
                } catch (Exception e) {
                    log.debug("Could not verify Bearer token ({}); checking fallback user header.", e.getMessage());
                }
            }
        }

        String headerUserId = request.getHeader("X-User-Id");
        if (headerUserId != null && !headerUserId.isBlank()) {
            return headerUserId.trim();
        }

        String headerEmail = request.getHeader("X-User-Email");
        if (headerEmail != null && !headerEmail.isBlank()) {
            return headerEmail.trim().toLowerCase();
        }

        return DEFAULT_USER_ID;
    }
}
