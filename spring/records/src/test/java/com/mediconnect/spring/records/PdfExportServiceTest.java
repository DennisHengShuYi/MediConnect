package com.mediconnect.spring.records;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;

import com.mediconnect.api.ErrorCode;
import com.mediconnect.api.IAppointmentService;
import com.mediconnect.api.IMedicalRecordService;
import com.mediconnect.api.IUserService;
import com.mediconnect.api.MediConnectException;
import com.mediconnect.api.dto.AllergyRequest;
import com.mediconnect.api.dto.AllergySeverity;
import com.mediconnect.api.dto.AppointmentDto;
import com.mediconnect.api.dto.AppointmentStatus;
import com.mediconnect.api.dto.Role;
import com.mediconnect.api.dto.UserDto;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

/** UC4.3. The User and Appointment modules are made up. Every test starts with no allergies and no records. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
class PdfExportServiceTest {

    private static final long DOCTOR = 10;
    private static final long PATIENT = 20;
    private static final long OTHER_PATIENT = 21;

    @Autowired
    IMedicalRecordService records;

    @Autowired
    AllergyRepository allergyRows;

    @Autowired
    ConsultationRecordRepository consultationRows;

    /** The mocks from RecordsTestApp. */
    @Autowired
    IAppointmentService appointments;

    @Autowired
    IUserService users;

    @BeforeEach
    void startWithNothing() {
        allergyRows.deleteAll();
        consultationRows.deleteAll();
        Mockito.reset(appointments, users);
        when(users.getUser(PATIENT)).thenReturn(person(PATIENT, "Test Patient"));
        when(users.getUser(OTHER_PATIENT)).thenReturn(person(OTHER_PATIENT, "Other Patient"));
    }

    private static UserDto person(long id, String name) {
        return new UserDto(id, name, null, null, null, Role.PATIENT, null, null, null);
    }

    private void addVisit(long appointmentId, long patientId, String notes) {
        LocalDateTime completedAt = LocalDateTime.of(2026, 12, 1, 10, 30).plusDays(appointmentId);
        when(appointments.getAppointment(appointmentId)).thenReturn(new AppointmentDto(appointmentId, patientId,
                "Test Patient", DOCTOR, "Dr Test", completedAt.minusMinutes(30), "Check-up",
                AppointmentStatus.COMPLETED, false, "https://meet.example/abc", completedAt));
        records.addNotes(DOCTOR, appointmentId, notes);
    }

    private String exported(long patientId) {
        return new String(records.exportHistoryAsPdf(patientId), StandardCharsets.ISO_8859_1);
    }

    @Test
    void aPatientWithRecordsGetsAPdfWithThem() {
        records.addAllergy(PATIENT, new AllergyRequest("Penicillin", AllergySeverity.SEVERE));
        addVisit(100, PATIENT, "Rest and fluids");

        String pdf = exported(PATIENT);

        assertTrue(pdf.startsWith("%PDF-1.4"));
        assertTrue(pdf.contains("(Patient: Test Patient)"));
        assertTrue(pdf.contains("Penicillin"));
        assertTrue(pdf.contains("(Notes: Rest and fluids)"));
        assertTrue(pdf.contains("Dr Test"));
    }

    @Test
    void thePdfHasOnlyTheRecordsOfThisPatient() {
        addVisit(100, PATIENT, "Mine");
        addVisit(101, OTHER_PATIENT, "Theirs");

        String pdf = exported(PATIENT);

        assertTrue(pdf.contains("(Notes: Mine)"));
        assertFalse(pdf.contains("Theirs"));
    }

    @Test
    void aPatientWithoutRecordsGetsNotFound() {
        MediConnectException e = assertThrows(MediConnectException.class, () -> records.exportHistoryAsPdf(PATIENT));

        assertEquals(ErrorCode.NOT_FOUND, e.getCode());
    }

    @Test
    void allergiesAloneAreNotEnoughForAPdf() {
        records.addAllergy(PATIENT, new AllergyRequest("Penicillin", AllergySeverity.SEVERE));

        MediConnectException e = assertThrows(MediConnectException.class, () -> records.exportHistoryAsPdf(PATIENT));

        assertEquals(ErrorCode.NOT_FOUND, e.getCode());
    }
}
