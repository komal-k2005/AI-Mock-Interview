package com.mockinterview.backend.entity;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class User {
    private String id;
    private String email;
    private String name;
    private String role = "USER";
    private String firebaseUid;
    private Boolean emailVerified = false;
    private String authProvider = "LOCAL";
    private String createdAt;
}
