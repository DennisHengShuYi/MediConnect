package com.mediconnect.api.dto;

/** The signed-in user behind a token. */
public record CurrentUser(
        Long userId,
        String name,
        Role role) {
}
