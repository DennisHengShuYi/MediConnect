package com.mediconnect.spring.records;

/** The body of POST /api/records. The doctor is not in it, because the doctor comes from the token. */
public record AddNotesRequest(Long appointmentId, String notes) {
}
