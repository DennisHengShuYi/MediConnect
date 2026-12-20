package com.mediconnect.spring.records;

import com.mediconnect.api.ErrorCode;
import com.mediconnect.api.MediConnectException;
import com.mediconnect.api.dto.AllergySeverity;

/** What valid records look like. The OSGi version must use the same rules and the same messages. */
final class RecordRules {

    static final int ALLERGY_NAME_LENGTH = 100;
    /** The same length as a name in the User module. */
    static final int PERSON_NAME_LENGTH = 100;
    static final int NOTES_LENGTH = 5000;
    static final int DIAGNOSIS_LENGTH = 1000;

    private RecordRules() {
    }

    /** The name without spaces at the start or the end. */
    static String requireAllergyName(String value) {
        if (value == null || value.isBlank()) {
            throw invalid("Please enter the name of the allergy.");
        }
        String name = value.strip();
        if (name.length() > ALLERGY_NAME_LENGTH) {
            throw invalid("The name of the allergy is too long. Use at most " + ALLERGY_NAME_LENGTH + " characters.");
        }
        return name;
    }

    static AllergySeverity requireSeverity(AllergySeverity severity) {
        if (severity == null) {
            throw invalid("Please choose how severe the allergy is: mild, moderate or severe.");
        }
        return severity;
    }

    /** The notes without spaces or empty lines at the start or the end. Lines inside the notes are kept. */
    static String requireNotes(String value) {
        if (value == null || value.isBlank()) {
            throw invalid("Please enter the consultation notes.");
        }
        String notes = value.strip();
        if (notes.length() > NOTES_LENGTH) {
            throw invalid("The notes are too long. Use at most " + NOTES_LENGTH + " characters.");
        }
        return notes;
    }

        /** The diagnosis without leading or trailing spaces. */
    static String requireDiagnosis(String value) {
        if (value == null || value.isBlank()) {
            throw invalid("Please enter the diagnosis.");
        }
        String diagnosis = value.strip();
        if (diagnosis.length() > DIAGNOSIS_LENGTH) {
            throw invalid("The diagnosis is too long. Use at most " + DIAGNOSIS_LENGTH + " characters.");
        }
        return diagnosis;
    }


    static MediConnectException invalid(String message) {
        return new MediConnectException(ErrorCode.VALIDATION, message);
    }
}
