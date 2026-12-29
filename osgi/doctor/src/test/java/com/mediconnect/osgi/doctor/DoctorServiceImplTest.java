package com.mediconnect.osgi.doctor;

import static java.time.DayOfWeek.FRIDAY;
import static java.time.DayOfWeek.MONDAY;
import static java.time.DayOfWeek.SUNDAY;
import static java.time.DayOfWeek.TUESDAY;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.List;

import com.mediconnect.api.ErrorCode;
import com.mediconnect.api.MediConnectException;
import com.mediconnect.api.dto.AccountStatus;
import com.mediconnect.api.dto.AddDoctorRequest;
import com.mediconnect.api.dto.CreateDoctorAccountRequest;
import com.mediconnect.api.dto.DoctorDto;
import com.mediconnect.api.dto.DoctorProfileDto;
import com.mediconnect.api.dto.LeaveDto;
import com.mediconnect.api.dto.LeaveRequest;
import com.mediconnect.api.dto.UpdateDoctorRequest;
import com.mediconnect.api.dto.UserDto;
import com.mediconnect.api.dto.WorkingHoursDto;
import com.mediconnect.api.event.DoctorApprovedEvent;
import com.mediconnect.api.event.LeaveBlockedEvent;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** Every rule of Module 2, in the order of the use cases. The Spring Boot version has the same tests. */
class DoctorServiceImplTest extends DoctorModuleTestBase {

    private static List<String> names(List<DoctorDto> doctors) {
        return doctors.stream().map(DoctorDto::name).toList();
    }

    private static UpdateDoctorRequest update(String specialization, String fee) {
        return new UpdateDoctorRequest(specialization, "MBBS, MRCP", "MMC-00002", new BigDecimal(fee));
    }

    // UC2.1 Search by specialization

    @Test
    void specializationsComeFromActiveDoctorsOnceEach() {
        doctor("Dr Tan", "Neurology");
        doctor("Dr Lim", "Cardiology");
        doctor("Dr Ali", "cardiology");
        doctors.removeDoctor(doctor("Dr Old", "Dermatology"), ADMIN_ID);

        List<String> found = doctors.listSpecializations();

        assertEquals(2, found.size(), found.toString());
        assertTrue(found.get(0).equalsIgnoreCase("Cardiology"));
        assertEquals("Neurology", found.get(1));
    }

    @Test
    void aSearchFindsOnlyActiveDoctorsOfThatSpecialization() {
        doctor("Dr Tan", "Cardiology");
        doctor("Dr Ali", "cardiology");
        doctor("Dr Lim", "Neurology");
        doctors.removeDoctor(doctor("Dr Old", "Cardiology"), ADMIN_ID);

        assertEquals(List.of("Dr Ali", "Dr Tan"), names(doctors.searchBySpecialization(" CARDIOLOGY ")));
    }

    @Test
    void aSearchCanFindNobody() {
        doctor("Dr Tan", "Cardiology");

        assertEquals(List.of(), doctors.searchBySpecialization("Oncology"));
        assertEquals(List.of(), doctors.searchBySpecialization("Cardio"));
    }

    @Test
    void aSearchNeedsASpecialization() {
        assertFails(ErrorCode.VALIDATION, "enter the specialization", () -> doctors.searchBySpecialization(" "));
        assertFails(ErrorCode.VALIDATION, "enter the specialization", () -> doctors.searchBySpecialization(null));
    }

    // UC2.2 View doctor profile

    @Test
    void aProfileHasTheFeeAndTheHoursInOrder() {
        Long id = doctor("Dr Tan", "Cardiology");
        doctors.addWorkingHours(id, hours(SUNDAY, "09:00", "10:00"));
        doctors.addWorkingHours(id, hours(MONDAY, "14:00", "17:00"));
        doctors.addWorkingHours(id, hours(MONDAY, "09:00", "12:00"));

        DoctorProfileDto profile = doctors.getDoctorProfile(id);

        assertEquals("Dr Tan", profile.name());
        assertEquals("Cardiology", profile.specialization());
        assertEquals("MBBS", profile.qualification());
        assertEquals(0, profile.consultationFee().compareTo(new BigDecimal("250")));
        assertEquals(List.of("MONDAY 09:00", "MONDAY 14:00", "SUNDAY 09:00"), profile.workingHours().stream()
                .map(hours -> hours.day() + " " + hours.startTime()).toList());
    }

    @Test
    void theProfileOfARemovedOrUnknownDoctorIsNotAvailable() {
        Long id = doctor("Dr Tan", "Cardiology");
        doctors.removeDoctor(id, ADMIN_ID);

        assertFails(ErrorCode.NOT_FOUND, "Doctor not available.", () -> doctors.getDoctorProfile(id));
        assertFails(ErrorCode.NOT_FOUND, "Doctor not available.", () -> doctors.getDoctorProfile(999L));
    }

    // UC2.3 List doctors

    @Test
    void onlyAnAdminsListHasRemovedDoctors() {
        assertEquals(List.of(), doctors.listDoctors(true));
        doctor("dr Tan", "Cardiology");
        doctor("Dr Lim", "Neurology");
        doctors.removeDoctor(doctor("Dr Ali", "Cardiology"), ADMIN_ID);

        assertEquals(List.of("Dr Lim", "dr Tan"), names(doctors.listDoctors(false)));
        List<DoctorDto> all = doctors.listDoctors(true);
        assertEquals(List.of("Dr Ali", "Dr Lim", "dr Tan"), names(all));
        assertEquals(List.of(false, true, true), all.stream().map(DoctorDto::active).toList());
    }

    // UC2.4 Set available days and hours

    @Test
    void aDoctorAddsHours() {
        Long id = doctor("Dr Tan", "Cardiology");

        WorkingHoursDto saved = doctors.addWorkingHours(id, hours(MONDAY, "09:00:59", "12:30"));

        assertEquals(MONDAY, saved.day());
        assertEquals(LocalTime.of(9, 0), saved.startTime());
        assertEquals(LocalTime.of(12, 30), saved.endTime());
        assertEquals(List.of(saved), doctors.getWorkingHours(id));
    }

    @ParameterizedTest
    @CsvSource({"MONDAY,,12:00,start time and the end time", "MONDAY,09:00,,start time and the end time",
            ",09:00,12:00,choose the day", "MONDAY,09:00,09:00,before the end", "MONDAY,09:01,09:00,before the end",
            "MONDAY,22:00,02:00,before the end"})
    void hoursNeedADayAndAnEndAfterTheStart(DayOfWeek day, String start, String end, String message) {
        Long id = doctor("Dr Tan", "Cardiology");

        assertFails(ErrorCode.VALIDATION, message, () -> doctors.addWorkingHours(id, hours(day, start, end)));
        assertEquals(List.of(), doctors.getWorkingHours(id));
    }

    /** The doctor already works from 09:00 to 12:00 on Monday. */
    @ParameterizedTest
    @CsvSource({"09:00,12:00", "08:00,09:01", "11:59,13:00", "10:00,11:00", "08:00,13:00"})
    void hoursThatOverlapAreRefused(String start, String end) {
        Long id = doctor("Dr Tan", "Cardiology");
        doctors.addWorkingHours(id, hours(MONDAY, "09:00", "12:00"));

        assertFails(ErrorCode.CONFLICT, "Monday from 09:00 to 12:00",
                () -> doctors.addWorkingHours(id, hours(MONDAY, start, end)));
        assertEquals(1, doctors.getWorkingHours(id).size());
    }

    @Test
    void hoursThatOnlyTouchOrAreOnAnotherDayAreFine() {
        Long id = doctor("Dr Tan", "Cardiology");
        Long other = doctor("Dr Lim", "Cardiology");
        doctors.addWorkingHours(id, hours(MONDAY, "09:00", "12:00"));

        doctors.addWorkingHours(id, hours(MONDAY, "08:00", "09:00"));
        doctors.addWorkingHours(id, hours(MONDAY, "12:00", "13:00"));
        doctors.addWorkingHours(id, hours(TUESDAY, "09:00", "12:00"));
        doctors.addWorkingHours(other, hours(MONDAY, "09:00", "12:00"));

        assertEquals(4, doctors.getWorkingHours(id).size());
    }

    @Test
    void aDoctorChangesHours() {
        Long id = doctor("Dr Tan", "Cardiology");
        Long morning = doctors.addWorkingHours(id, hours(MONDAY, "09:00", "12:00")).id();
        doctors.addWorkingHours(id, hours(MONDAY, "14:00", "17:00"));

        WorkingHoursDto changed = doctors.updateWorkingHours(id, morning, hours(MONDAY, "10:00", "13:00"));

        assertEquals(new WorkingHoursDto(morning, MONDAY, LocalTime.of(10, 0), LocalTime.of(13, 0)), changed);
        assertFails(ErrorCode.CONFLICT, "Monday from 14:00 to 17:00",
                () -> doctors.updateWorkingHours(id, morning, hours(MONDAY, "10:00", "15:00")));
        assertEquals(changed, doctors.getWorkingHours(id).get(0));
    }

    @Test
    void aDoctorRemovesHours() {
        Long id = doctor("Dr Tan", "Cardiology");
        Long hoursId = doctors.addWorkingHours(id, hours(FRIDAY, "09:00", "12:00")).id();

        doctors.removeWorkingHours(id, hoursId);

        assertEquals(List.of(), doctors.getWorkingHours(id));
        assertFails(ErrorCode.NOT_FOUND, "working hours do not exist",
                () -> doctors.removeWorkingHours(id, hoursId));
    }

    @Test
    void nobodyCanChangeTheHoursOfAnotherDoctor() {
        Long id = doctor("Dr Tan", "Cardiology");
        Long other = doctor("Dr Lim", "Cardiology");
        Long hoursId = doctors.addWorkingHours(id, hours(FRIDAY, "09:00", "12:00")).id();

        assertFails(ErrorCode.NOT_FOUND, "working hours do not exist",
                () -> doctors.updateWorkingHours(other, hoursId, hours(FRIDAY, "10:00", "11:00")));
        assertFails(ErrorCode.NOT_FOUND, "working hours do not exist",
                () -> doctors.removeWorkingHours(other, hoursId));
        assertEquals(LocalTime.of(9, 0), doctors.getWorkingHours(id).get(0).startTime());
    }

    @Test
    void hoursAddedAtTheSameMomentCannotOverlap() throws Exception {
        Long id = doctor("Dr Tan", "Cardiology");

        List<Throwable> errors = atTheSameMoment(6,
                () -> doctors.addWorkingHours(id, hours(MONDAY, "09:00", "12:00")));

        assertEquals(5, errors.size(), errors.toString());
        errors.forEach(e -> assertEquals(ErrorCode.CONFLICT, ((MediConnectException) e).getCode()));
        assertEquals(1, doctors.getWorkingHours(id).size());
    }

    // UC2.5 Block leave dates

    @Test
    void aDoctorBlocksLeaveAndModule3IsTold() {
        Long id = doctor("Dr Tan", "Cardiology");

        LeaveDto later = doctors.blockLeave(id, leave(10, 12));
        LeaveDto sooner = doctors.blockLeave(id, new LeaveRequest(TODAY.plusDays(1), TODAY.plusDays(1), "  "));

        assertEquals("Conference", later.reason());
        assertNull(sooner.reason());
        assertEquals(List.of(sooner, later), doctors.listLeaves(id));
        assertEquals(List.of(new LeaveBlockedEvent(id, TODAY.plusDays(10), TODAY.plusDays(12)),
                new LeaveBlockedEvent(id, TODAY.plusDays(1), TODAY.plusDays(1))), events.all());
    }

    @Test
    void leaveCanStartTodayButNotYesterday() {
        Long id = doctor("Dr Tan", "Cardiology");

        assertFails(ErrorCode.VALIDATION, "cannot be in the past", () -> doctors.blockLeave(id, leave(-1, 3)));
        assertFails(ErrorCode.VALIDATION, "before the start date", () -> doctors.blockLeave(id, leave(3, 2)));
        assertFails(ErrorCode.VALIDATION, "start date and the end date",
                () -> doctors.blockLeave(id, new LeaveRequest(null, TODAY, null)));
        assertFails(ErrorCode.VALIDATION, "start date and the end date",
                () -> doctors.blockLeave(id, new LeaveRequest(TODAY, null, null)));
        assertEquals(List.of(), events.all());

        assertEquals(TODAY, doctors.blockLeave(id, leave(0, 0)).endDate());
    }

    /** The doctor already has leave from day 10 to day 12. */
    @ParameterizedTest
    @CsvSource({"10,12", "8,10", "12,14", "11,11", "8,14"})
    void leaveThatOverlapsIsRefused(int firstDay, int lastDay) {
        Long id = doctor("Dr Tan", "Cardiology");
        doctors.blockLeave(id, leave(10, 12));

        assertFails(ErrorCode.CONFLICT, "overlap your leave from " + TODAY.plusDays(10) + " to " + TODAY.plusDays(12),
                () -> doctors.blockLeave(id, leave(firstDay, lastDay)));
        assertEquals(1, events.all().size());
    }

    @Test
    void leaveOnTheDaysBeforeAndAfterIsFine() {
        Long id = doctor("Dr Tan", "Cardiology");
        doctors.blockLeave(id, leave(10, 12));

        doctors.blockLeave(id, leave(9, 9));
        doctors.blockLeave(id, leave(13, 13));
        doctors.blockLeave(doctor("Dr Lim", "Cardiology"), leave(10, 12));

        assertEquals(3, doctors.listLeaves(id).size());
    }

    @Test
    void aReasonCanHave255Characters() {
        Long id = doctor("Dr Tan", "Cardiology");

        assertFails(ErrorCode.VALIDATION, "at most 255 characters",
                () -> doctors.blockLeave(id, new LeaveRequest(TODAY, TODAY, "x".repeat(256))));
        assertEquals(255, doctors.blockLeave(id, new LeaveRequest(TODAY, TODAY, "x".repeat(255))).reason().length());
    }

    @Test
    void aDoctorCancelsOnlyTheirOwnLeave() {
        Long id = doctor("Dr Tan", "Cardiology");
        Long other = doctor("Dr Lim", "Cardiology");
        Long leaveId = doctors.blockLeave(id, leave(1, 2)).id();

        assertFails(ErrorCode.NOT_FOUND, "leave does not exist", () -> doctors.cancelLeave(other, leaveId));
        assertTrue(doctors.isOnLeave(id, TODAY.plusDays(1)));
        doctors.cancelLeave(id, leaveId);
        assertFalse(doctors.isOnLeave(id, TODAY.plusDays(1)));
        assertFails(ErrorCode.NOT_FOUND, "leave does not exist", () -> doctors.cancelLeave(id, leaveId));
    }

    @Test
    void theFirstAndTheLastDayAreBothLeave() {
        Long id = doctor("Dr Tan", "Cardiology");
        doctors.blockLeave(id, leave(10, 12));

        assertEquals(List.of(false, true, true, true, false), List.of(9, 10, 11, 12, 13).stream()
                .map(day -> doctors.isOnLeave(id, TODAY.plusDays(day))).toList());
    }

    @Test
    void leaveBlockedAtTheSameMomentCannotOverlap() throws Exception {
        Long id = doctor("Dr Tan", "Cardiology");

        List<Throwable> errors = atTheSameMoment(6, () -> doctors.blockLeave(id, leave(1, 3)));

        assertEquals(5, errors.size(), errors.toString());
        errors.forEach(e -> assertEquals(ErrorCode.CONFLICT, ((MediConnectException) e).getCode()));
        assertEquals(1, doctors.listLeaves(id).size());
        assertEquals(1, events.all().size());
    }

    // UC2.6 Add doctor, and UC1.5 when Module 1 approves one

    @Test
    void anAdminAddsADoctorWithAnAccount() {
        DoctorDto added = doctors.addDoctor(doctorRequest("Dr Tan", " Cardiology ", "350.50"));

        UserDto account = users.getUser(added.doctorId());
        assertEquals("dr.tan@example.com", account.email());
        assertEquals(new DoctorDto(account.id(), "Dr Tan", "Cardiology", "MBBS", "MMC-00001",
                new BigDecimal("350.50"), true), doctors.getDoctor(added.doctorId()));
    }

    @ParameterizedTest
    @CsvSource({"199.99,between RM 200", "2000.01,between RM 200", "250.005,2 decimal places",
            ",enter the consultation fee"})
    void aWrongFeeIsRefused(String fee, String message) {
        assertFails(ErrorCode.VALIDATION, message,
                () -> doctors.addDoctor(doctorRequest("Dr Tan", "Cardiology", fee)));
        assertEquals(0, users.count());
        assertEquals(0, countRecords());
    }

    @ParameterizedTest
    @CsvSource({"200", "200.01", "1999.99", "2000.00", "250.500"})
    void aFeeUpToTheLimitsIsSaved(String fee) {
        Long id = doctors.addDoctor(doctorRequest("Dr Tan", "Cardiology", fee)).doctorId();

        assertEquals(0, doctors.getDoctor(id).consultationFee().compareTo(new BigDecimal(fee)));
    }

    @ParameterizedTest
    @CsvSource({"' ',MBBS,MMC-1,enter the specialization", "Cardiology,,MMC-1,enter the qualification",
            "Cardiology,MBBS,'',enter the licence number",
            "Cardiology,MBBS,123456789012345678901234567890123456789012345678901,at most 50 characters"})
    void everyDetailOfADoctorIsNeeded(String specialization, String qualification, String licence, String message) {
        assertFails(ErrorCode.VALIDATION, message, () -> doctors.addDoctor(new AddDoctorRequest("Dr Tan",
                "tan@example.com", "0123456789", specialization, qualification, licence, new BigDecimal("200"))));
        assertEquals(0, users.count());
    }

    @Test
    void anEmailThatIsTakenAddsNothing() {
        doctor("Dr Tan", "Cardiology");

        assertFails(ErrorCode.CONFLICT, "already registered", () -> doctor("Dr Tan", "Neurology"));
        assertEquals(1, users.count());
        assertEquals(1, countRecords());
    }

    /** Module 1 has already saved the account, so it is deactivated instead of rolled back. */
    @Test
    void theAccountIsDeactivatedWhenTheRecordCannotBeSaved() {
        execute("DROP TABLE doctor_record");

        assertThrows(IllegalStateException.class, () -> doctor("Dr Tan", "Cardiology"));
        assertEquals(1, users.count());
        assertEquals(AccountStatus.DEACTIVATED, users.getUser(1L).status());
    }

    @Test
    void anApprovedDoctorGetsARecord() {
        Long id = users.createDoctorAccount(
                new CreateDoctorAccountRequest("Dr Ali", "ali@example.com", "0123456789")).id();
        assertFails(ErrorCode.NOT_FOUND, "doctor does not exist", () -> doctors.getDoctor(id));

        approve(new DoctorApprovedEvent(id, "Neurology", "MBBS", "MMC-00009", new BigDecimal("300.00")));

        assertEquals(new DoctorDto(id, "Dr Ali", "Neurology", "MBBS", "MMC-00009", new BigDecimal("300.00"), true),
                doctors.getDoctor(id));
    }

    // UC2.7 Manage doctor records

    @Test
    void anAdminChangesADoctor() {
        Long id = doctor("Dr Tan", "Cardiology");

        DoctorDto changed = doctors.updateDoctor(id, update("Neurology", "500.00"));

        assertEquals(new DoctorDto(id, "Dr Tan", "Neurology", "MBBS, MRCP", "MMC-00002", new BigDecimal("500.00"),
                true), changed);
        assertEquals(changed, doctors.getDoctor(id));
    }

    @Test
    void aWrongChangeIsNotSaved() {
        Long id = doctor("Dr Tan", "Cardiology");

        assertFails(ErrorCode.VALIDATION, "between RM 200", () -> doctors.updateDoctor(id, update("Neurology", "100")));
        assertFails(ErrorCode.VALIDATION, "enter the specialization", () -> doctors.updateDoctor(id, update("", "300")));
        assertEquals("Cardiology", doctors.getDoctor(id).specialization());
    }

    @Test
    void aRemovedDoctorKeepsTheRecordButLosesTheAccount() {
        Long id = doctor("Dr Tan", "Cardiology");

        doctors.removeDoctor(id, ADMIN_ID);

        assertEquals(AccountStatus.DEACTIVATED, users.getUser(id).status());
        assertEquals("Dr Tan", doctors.getDoctor(id).name());
        assertFalse(doctors.getDoctor(id).active());
        assertFails(ErrorCode.CONFLICT, "already been removed", () -> doctors.removeDoctor(id, ADMIN_ID));
        assertFails(ErrorCode.CONFLICT, "already been removed",
                () -> doctors.updateDoctor(id, update("Neurology", "500")));
    }

    @Test
    void aDoctorWhoDoesNotExistIsNotFound() {
        assertFails(ErrorCode.NOT_FOUND, "doctor does not exist", () -> doctors.getDoctor(999L));
        assertFails(ErrorCode.NOT_FOUND, "doctor does not exist", () -> doctors.removeDoctor(999L, ADMIN_ID));
        assertFails(ErrorCode.NOT_FOUND, "doctor does not exist",
                () -> doctors.updateDoctor(999L, update("Neurology", "500")));
        assertFails(ErrorCode.NOT_FOUND, "doctor does not exist", () -> doctors.getWorkingHours(999L));
        assertFails(ErrorCode.NOT_FOUND, "doctor does not exist",
                () -> doctors.addWorkingHours(999L, hours(MONDAY, "09:00", "12:00")));
        assertFails(ErrorCode.NOT_FOUND, "doctor does not exist", () -> doctors.listLeaves(999L));
        assertFails(ErrorCode.NOT_FOUND, "doctor does not exist", () -> doctors.blockLeave(999L, leave(1, 1)));
        assertFails(ErrorCode.NOT_FOUND, "doctor does not exist", () -> doctors.isOnLeave(999L, TODAY));
    }
}
