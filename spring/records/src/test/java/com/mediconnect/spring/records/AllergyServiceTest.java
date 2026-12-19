package com.mediconnect.spring.records;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import com.mediconnect.api.ErrorCode;
import com.mediconnect.api.IMedicalRecordService;
import com.mediconnect.api.MediConnectException;
import com.mediconnect.api.dto.AllergyDto;
import com.mediconnect.api.dto.AllergyRequest;
import com.mediconnect.api.dto.AllergySeverity;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

/** UC4.1. Every test starts with an empty allergy table. Patients 1 and 2 are only numbers here. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
class AllergyServiceTest {

    private static final long PATIENT = 1;
    private static final long OTHER_PATIENT = 2;

    @Autowired
    IMedicalRecordService records;

    @Autowired
    AllergyRepository allergyRows;

    @BeforeEach
    void startWithNothing() {
        allergyRows.deleteAll();
    }

    private static MediConnectException assertFails(ErrorCode code, Executable action) {
        MediConnectException e = assertThrows(MediConnectException.class, action);
        assertEquals(code, e.getCode(), e.getMessage());
        return e;
    }

    private AllergyDto add(long patientId, String name, AllergySeverity severity) {
        return records.addAllergy(patientId, new AllergyRequest(name, severity));
    }

    @Test
    void aPatientCanRecordAnAllergy() {
        AllergyDto allergy = add(PATIENT, "Penicillin", AllergySeverity.SEVERE);

        assertNotNull(allergy.id());
        assertEquals("Penicillin", allergy.name());
        assertEquals(AllergySeverity.SEVERE, allergy.severity());
        assertEquals(List.of(allergy), records.getAllergies(PATIENT));
    }

    @Test
    void spacesAroundTheNameAreRemoved() {
        assertEquals("Penicillin", add(PATIENT, "  Penicillin  ", AllergySeverity.MILD).name());
    }

    @ParameterizedTest
    @ValueSource(strings = {"Penicillin", "PENICILLIN", "penicillin", " Penicillin "})
    void theSameAllergyTwiceIsAConflict(String secondTime) {
        add(PATIENT, "Penicillin", AllergySeverity.SEVERE);

        assertFails(ErrorCode.CONFLICT, () -> add(PATIENT, secondTime, AllergySeverity.MILD));

        assertEquals(1, records.getAllergies(PATIENT).size());
    }

    @Test
    void twoPatientsCanHaveTheSameAllergy() {
        add(PATIENT, "Penicillin", AllergySeverity.SEVERE);
        add(OTHER_PATIENT, "Penicillin", AllergySeverity.MILD);

        assertEquals(AllergySeverity.SEVERE, records.getAllergies(PATIENT).get(0).severity());
        assertEquals(AllergySeverity.MILD, records.getAllergies(OTHER_PATIENT).get(0).severity());
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" ", "   "})
    void theNameIsRequired(String name) {
        assertFails(ErrorCode.VALIDATION, () -> add(PATIENT, name, AllergySeverity.MILD));
    }

    @Test
    void theSeverityIsRequired() {
        assertFails(ErrorCode.VALIDATION, () -> add(PATIENT, "Penicillin", null));
    }

    @Test
    void thereMustBeAnAllergy() {
        assertFails(ErrorCode.VALIDATION, () -> records.addAllergy(PATIENT, null));
    }

    @Test
    void theNameCanBeAsLongAsTheLimitButNotLonger() {
        add(PATIENT, "a".repeat(RecordRules.ALLERGY_NAME_LENGTH), AllergySeverity.MILD);

        MediConnectException e = assertFails(ErrorCode.VALIDATION,
                () -> add(PATIENT, "b".repeat(RecordRules.ALLERGY_NAME_LENGTH + 1), AllergySeverity.MILD));

        assertTrue(e.getMessage().contains("too long"), e.getMessage());
    }

    @Test
    void aPatientOnlySeesTheirOwnAllergiesSortedByName() {
        add(PATIENT, "Peanuts", AllergySeverity.SEVERE);
        add(PATIENT, "Aspirin", AllergySeverity.MILD);
        add(OTHER_PATIENT, "Latex", AllergySeverity.MODERATE);

        List<String> names = records.getAllergies(PATIENT).stream().map(AllergyDto::name).toList();

        assertEquals(List.of("Aspirin", "Peanuts"), names);
        assertEquals(List.of(), records.getAllergies(99L));
    }

    @Test
    void aPatientCanRemoveAnAllergyAndRecordItAgain() {
        AllergyDto allergy = add(PATIENT, "Penicillin", AllergySeverity.SEVERE);

        records.removeAllergy(PATIENT, allergy.id());

        assertEquals(List.of(), records.getAllergies(PATIENT));
        add(PATIENT, "Penicillin", AllergySeverity.SEVERE);
    }

    @Test
    void anAllergyThatIsAlreadyRemovedIsNotFound() {
        AllergyDto allergy = add(PATIENT, "Penicillin", AllergySeverity.SEVERE);
        records.removeAllergy(PATIENT, allergy.id());

        assertFails(ErrorCode.NOT_FOUND, () -> records.removeAllergy(PATIENT, allergy.id()));
    }

    @Test
    void aPatientCannotRemoveTheAllergyOfSomeoneElse() {
        AllergyDto allergy = add(PATIENT, "Penicillin", AllergySeverity.SEVERE);

        assertFails(ErrorCode.NOT_FOUND, () -> records.removeAllergy(OTHER_PATIENT, allergy.id()));

        assertEquals(1, records.getAllergies(PATIENT).size());
    }
}
