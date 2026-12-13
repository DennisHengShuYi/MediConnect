package com.mediconnect.api.dto;

/** UC2.6. Account details only; the doctor record stays in the Doctor component. */
public record CreateDoctorAccountRequest(
        String name,
        String email,
        String contactNumber) {
}
