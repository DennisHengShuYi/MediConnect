package com.mediconnect.api.dto;

/** UC1.1 alternative flow. */
public record CreateAdminRequest(
        String name,
        String email,
        String password,
        String contactNumber) {
}
