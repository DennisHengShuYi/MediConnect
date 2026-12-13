package com.mediconnect.api.dto;

/** UC1.4. */
public record UpdateProfileRequest(
        String name,
        String email,
        String contactNumber,
        String address) {
}
