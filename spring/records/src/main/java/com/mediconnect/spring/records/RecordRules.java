package com.mediconnect.spring.records;

import com.mediconnect.api.ErrorCode;
import com.mediconnect.api.MediConnectException;
import com.mediconnect.api.dto.AllergySeverity;

/** What a valid allergy looks like. The OSGi version must use the same rules and the same messages. */
final class RecordRules {

    static final int ALLERGY_NAME_LENGTH = 100;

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

    static MediConnectException invalid(String message) {
        return new MediConnectException(ErrorCode.VALIDATION, message);
    }
}
