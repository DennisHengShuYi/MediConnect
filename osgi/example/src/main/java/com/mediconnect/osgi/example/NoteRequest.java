package com.mediconnect.osgi.example;

/** What the user sends to add a note. In your module, use the requests from mediconnect-api. */
public record NoteRequest(String text) {
}
