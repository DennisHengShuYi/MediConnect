package com.mediconnect.api.dto;

/** UC1.2. The client sends the token with every request. */
public record SignInResult(
        String token,
        Long userId,
        Role role) {
}
