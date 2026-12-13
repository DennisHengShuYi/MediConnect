package com.mediconnect.osgi.example;

import java.time.LocalDateTime;

/** A note, as sent to the user. In your module, use the DTOs from mediconnect-api. */
public record NoteDto(Long id, String text, LocalDateTime createdAt) {
}
