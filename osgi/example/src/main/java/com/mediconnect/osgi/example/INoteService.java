package com.mediconnect.osgi.example;

import java.util.List;

/** In your module, this is the interface you implement from mediconnect-api. */
public interface INoteService {

    /** Fails with VALIDATION if the text is empty or longer than 255 characters. */
    NoteDto addNote(NoteRequest request);

    /** Newest first. */
    List<NoteDto> listNotes();

    /** Fails with NOT_FOUND if there is no such note. */
    NoteDto getNote(Long noteId);

    /** Fails with NOT_FOUND if there is no such note. */
    void removeNote(Long noteId);
}
