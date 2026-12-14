package com.mediconnect.spring.user;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.stream.Stream;

import com.mediconnect.api.ErrorCode;
import com.mediconnect.api.MediConnectException;
import com.mediconnect.api.dto.AccountStatus;
import com.mediconnect.api.dto.CreateAdminRequest;
import com.mediconnect.api.dto.CreateDoctorAccountRequest;
import com.mediconnect.api.dto.Gender;
import com.mediconnect.api.dto.PendingDoctorDto;
import com.mediconnect.api.dto.RegisterRequest;
import com.mediconnect.api.dto.Role;
import com.mediconnect.api.dto.UpdateProfileRequest;
import com.mediconnect.api.dto.UserDto;
import com.mediconnect.api.event.DoctorApprovedEvent;
import com.mediconnect.api.event.DoctorDeactivatedEvent;
import com.mediconnect.spring.user.fake.FakeEmailSender.Email;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

class UserServiceImplTest extends UserModuleTestBase {

    private static final BigDecimal FEE = new BigDecimal("300.00");
    private static final Long UNKNOWN_ID = 999_999L;

    @Nested
    class Register {

        @Test
        void aPatientIsActive() {
            UserDto saved = patient("Test Patient", "patient@example.com");

            assertNotNull(saved.id());
            assertEquals(new UserDto(saved.id(), "Test Patient", "patient@example.com", "0123456789", null,
                    Role.PATIENT, AccountStatus.ACTIVE, LocalDate.of(2000, 1, 31), Gender.FEMALE), saved);
            assertEquals(saved, users.getUser(saved.id()));
        }

        @Test
        void aDoctorIsPending() {
            UserDto saved = pendingDoctor("Test Doctor", "doctor@example.com");

            assertEquals(Role.DOCTOR, saved.role());
            assertEquals(AccountStatus.PENDING, saved.status());
            assertNull(saved.dateOfBirth());
            assertNull(saved.gender());
        }

        @ParameterizedTest
        @NullSource
        @ValueSource(strings = "ADMIN")
        void nobodyCanRegisterAsAdminOrWithoutARole(Role role) {
            RegisterRequest request = new RegisterRequest("Test", "test@example.com", PASSWORD, "0123456789", role,
                    LocalDate.of(2000, 1, 31), Gender.MALE, "Cardiology", "MBBS", "MMC-1");

            assertFails(ErrorCode.VALIDATION, "role", () -> users.register(request));
            assertEquals(0, accounts.count());
        }

        @ParameterizedTest
        @ValueSource(strings = {"same@example.com", "SAME@Example.COM", "  same@example.com "})
        void anEmailCanOnlyBeUsedOnce(String email) {
            patient("First", "same@example.com");

            assertFails(ErrorCode.CONFLICT, "already registered", () -> pendingDoctor("Second", email));
            assertEquals(1, accounts.count());
        }

        /** Both versions check every field before they look for the email, so they give the same answer. */
        @Test
        void aWrongFieldIsReportedBeforeARegisteredEmail() {
            patient("First", "taken@example.com");

            assertFails(ErrorCode.VALIDATION, "password", () -> users.register(new RegisterRequest("Second",
                    "taken@example.com", "short", "0123456789", Role.PATIENT, LocalDate.of(2000, 1, 31),
                    Gender.FEMALE, null, null, null)));
            assertFails(ErrorCode.VALIDATION, "password", () -> users.createAdmin(
                    new CreateAdminRequest("Second", "taken@example.com", "short", "0123456789")));
        }

        @Test
        void twoPeopleCannotRegisterTheSameEmailAtTheSameMoment() throws Exception {
            List<Throwable> errors = atTheSameMoment(6, () -> patient("Test", "race@example.com"));

            assertEquals(1, accounts.count());
            assertEquals(5, errors.size());
            assertAllConflicts(errors);
        }

        /** Each line changes one field of a request that is fine otherwise. */
        static Stream<Arguments> wrongDetails() {
            return Stream.of(
                    Arguments.of("name", patientWith(null, "a@example.com", PASSWORD, "0123456789")),
                    Arguments.of("name", patientWith("  ", "a@example.com", PASSWORD, "0123456789")),
                    Arguments.of("name", patientWith("x".repeat(101), "a@example.com", PASSWORD, "0123456789")),
                    Arguments.of("email", patientWith("Test", null, PASSWORD, "0123456789")),
                    Arguments.of("email", patientWith("Test", "no-at-sign", PASSWORD, "0123456789")),
                    Arguments.of("email", patientWith("Test", "a@b", PASSWORD, "0123456789")),
                    Arguments.of("email", patientWith("Test", "a b@example.com", PASSWORD, "0123456789")),
                    Arguments.of("email", patientWith("Test", "a@example.com\nBcc:b@c.com", PASSWORD, "0123456789")),
                    Arguments.of("email", patientWith("Test", "x".repeat(250) + "@example.com", PASSWORD, "0123456789")),
                    Arguments.of("password", patientWith("Test", "a@example.com", null, "0123456789")),
                    Arguments.of("password", patientWith("Test", "a@example.com", "1234567", "0123456789")),
                    Arguments.of("password", patientWith("Test", "a@example.com", " ".repeat(8), "0123456789")),
                    Arguments.of("password", patientWith("Test", "a@example.com", "x".repeat(73), "0123456789")),
                    Arguments.of("password", patientWith("Test", "a@example.com", "密".repeat(25), "0123456789")),
                    Arguments.of("contact number", patientWith("Test", "a@example.com", PASSWORD, null)),
                    Arguments.of("contact number", patientWith("Test", "a@example.com", PASSWORD, "012345678")),
                    Arguments.of("contact number", patientWith("Test", "a@example.com", PASSWORD, "01234567890")),
                    Arguments.of("contact number", patientWith("Test", "a@example.com", PASSWORD, "01234abcde")),
                    Arguments.of("date of birth", patientBorn(null, Gender.MALE)),
                    Arguments.of("date of birth", patientBorn(LocalDate.now().plusDays(2), Gender.MALE)),
                    Arguments.of("gender", patientBorn(LocalDate.of(2000, 1, 31), null)),
                    Arguments.of("specialization", doctorWith(null, "MBBS", "MMC-1")),
                    Arguments.of("qualification", doctorWith("Cardiology", " ", "MMC-1")),
                    Arguments.of("licence number", doctorWith("Cardiology", "MBBS", null)),
                    Arguments.of("licence number", doctorWith("Cardiology", "MBBS", "x".repeat(51))));
        }

        private static RegisterRequest patientWith(String name, String email, String password, String phone) {
            return new RegisterRequest(name, email, password, phone, Role.PATIENT, LocalDate.of(2000, 1, 31),
                    Gender.MALE, null, null, null);
        }

        private static RegisterRequest patientBorn(LocalDate born, Gender gender) {
            return new RegisterRequest("Test", "a@example.com", PASSWORD, "0123456789", Role.PATIENT, born, gender,
                    null, null, null);
        }

        private static RegisterRequest doctorWith(String specialization, String qualification, String licence) {
            return new RegisterRequest("Test", "a@example.com", PASSWORD, "0123456789", Role.DOCTOR, null, null,
                    specialization, qualification, licence);
        }

        @ParameterizedTest(name = "{index}: {0}")
        @MethodSource("wrongDetails")
        void theErrorNamesTheWrongField(String field, RegisterRequest request) {
            assertFails(ErrorCode.VALIDATION, field, () -> users.register(request));
            assertEquals(0, accounts.count());
        }

        @ParameterizedTest
        @ValueSource(ints = {8, 72})
        void theShortestAndLongestPasswordsWork(int length) {
            String password = "p".repeat(length);

            users.register(patientWith("Test", "a@example.com", password, "0123456789"));

            assertNotNull(auth.signIn("a@example.com", password).token());
        }

        @Test
        void thePasswordIsSavedAsABcryptHash() {
            Long id = patient("Test", "test@example.com").id();

            String hash = accounts.findById(id).orElseThrow().getPasswordHash();
            assertTrue(hash.startsWith("$2a$10$"), hash);
            assertFalse(users.getUser(id).toString().contains(hash));
        }
    }

    @Nested
    class OtherWaysToCreateAccounts {

        @Test
        void aNewAdminIsActive() {
            UserDto admin = admin("Test Admin", "admin@example.com");

            assertEquals(Role.ADMIN, admin.role());
            assertEquals(AccountStatus.ACTIVE, admin.status());
        }

        @Test
        void aNewAdminNeedsAFreeEmail() {
            patient("Test", "taken@example.com");

            assertFails(ErrorCode.CONFLICT, () -> admin("Test Admin", "taken@example.com"));
        }

        @Test
        void aDoctorAddedByAnAdminIsActiveAndGetsALink() throws InterruptedException {
            UserDto doctor = users.createDoctorAccount(
                    new CreateDoctorAccountRequest("Test Doctor", "doctor@example.com", "0123456789"));

            assertEquals(Role.DOCTOR, doctor.role());
            assertEquals(AccountStatus.ACTIVE, doctor.status());
            assertEquals(List.of(), events.all());
            Email email = emails.next();
            assertEquals("doctor@example.com", email.to());
            auth.resetPassword(email.token(), "new-password-1", "new-password-1");
            assertEquals(doctor.id(), auth.signIn("doctor@example.com", "new-password-1").userId());
        }
    }

    @Nested
    class UpdateProfile {

        @Test
        void savesEveryField() {
            UserDto before = patient("Old Name", "old@example.com");

            UserDto after = users.updateProfile(before.id(),
                    new UpdateProfileRequest(" New Name ", "New@Example.com", "0198765432", "1 Test Street"));

            assertEquals(new UserDto(before.id(), "New Name", "new@example.com", "0198765432", "1 Test Street",
                    Role.PATIENT, AccountStatus.ACTIVE, before.dateOfBirth(), before.gender()), after);
            assertEquals(after, users.getUser(before.id()));
        }

        @Test
        void youCanKeepYourEmailAndLeaveTheAddressEmpty() {
            UserDto before = patient("Test", "same@example.com");

            UserDto after = users.updateProfile(before.id(),
                    new UpdateProfileRequest("Test", "same@example.com", "0123456789", " "));

            assertEquals("same@example.com", after.email());
            assertNull(after.address());
        }

        @Test
        void youCannotTakeSomeoneElsesEmail() {
            patient("Other", "taken@example.com");
            UserDto me = patient("Me", "me@example.com");

            assertFails(ErrorCode.CONFLICT, "already registered", () -> users.updateProfile(me.id(),
                    new UpdateProfileRequest("Changed", "TAKEN@example.com", "0123456789", null)));
            assertEquals(me, users.getUser(me.id()));
        }

        @Test
        void wrongDetailsChangeNothing() {
            UserDto me = patient("Me", "me@example.com");

            assertFails(ErrorCode.VALIDATION, "contact number", () -> users.updateProfile(me.id(),
                    new UpdateProfileRequest("Changed", "me@example.com", "123", null)));
            assertFails(ErrorCode.VALIDATION, "address", () -> users.updateProfile(me.id(),
                    new UpdateProfileRequest("Changed", "me@example.com", "0123456789", "x".repeat(256))));
            assertEquals(me, users.getUser(me.id()));
        }
    }

    @Nested
    class ApproveDoctor {

        @Test
        void theListShowsOnlyPendingDoctors() {
            patient("Patient", "patient@example.com");
            doctor("Approved", "approved@example.com");
            UserDto pending = pendingDoctor("Pending", "pending@example.com");

            assertEquals(List.of(new PendingDoctorDto(pending.id(), "Pending", "pending@example.com", "Cardiology",
                    "MBBS", "MMC-00001")), users.listPendingDoctors());
        }

        @Test
        void anApprovedDoctorIsActiveAndOneEventIsSent() {
            Long id = pendingDoctor("Test Doctor", "doctor@example.com").id();

            UserDto approved = users.approveDoctor(id, FEE);

            assertEquals(AccountStatus.ACTIVE, approved.status());
            assertEquals(AccountStatus.ACTIVE, users.getUser(id).status());
            assertEquals(List.of(new DoctorApprovedEvent(id, "Cardiology", "MBBS", "MMC-00001", FEE)), events.all());
        }

        @Test
        void theFeeIsRm200WhenLeftEmpty() {
            users.approveDoctor(pendingDoctor("Test Doctor", "doctor@example.com").id(), null);

            DoctorApprovedEvent event = (DoctorApprovedEvent) events.all().get(0);
            assertEquals(new BigDecimal("200.00"), event.consultationFee());
        }

        @ParameterizedTest
        @ValueSource(strings = {"200", "2000"})
        void theLowestAndHighestFeesWork(BigDecimal fee) {
            Long id = pendingDoctor("Test Doctor", "doctor@example.com").id();

            assertEquals(AccountStatus.ACTIVE, users.approveDoctor(id, fee).status());
        }

        @ParameterizedTest
        @ValueSource(strings = {"199.99", "2000.01", "-300", "250.555"})
        void otherFeesAreRefused(BigDecimal fee) {
            Long id = pendingDoctor("Test Doctor", "doctor@example.com").id();

            assertFails(ErrorCode.VALIDATION, "fee", () -> users.approveDoctor(id, fee));
            assertEquals(AccountStatus.PENDING, users.getUser(id).status());
            assertEquals(List.of(), events.all());
        }

        @Test
        void aRejectedDoctorKeepsTheReason() {
            Long id = pendingDoctor("Test Doctor", "doctor@example.com").id();

            assertEquals(AccountStatus.REJECTED, users.rejectDoctor(id, " Licence not found ").status());
            assertEquals("Licence not found", accounts.findById(id).orElseThrow().getRejectionReason());
            assertEquals(List.of(), events.all());
        }

        @ParameterizedTest
        @NullSource
        @ValueSource(strings = " ")
        void aReasonIsNeededToReject(String reason) {
            Long id = pendingDoctor("Test Doctor", "doctor@example.com").id();

            assertFails(ErrorCode.VALIDATION, "reason", () -> users.rejectDoctor(id, reason));
            assertEquals(AccountStatus.PENDING, users.getUser(id).status());
        }

        @Test
        void aDoctorCanOnlyBeHandledOnce() {
            Long approved = pendingDoctor("Approved", "approved@example.com").id();
            users.approveDoctor(approved, FEE);
            Long rejected = pendingDoctor("Rejected", "rejected@example.com").id();
            users.rejectDoctor(rejected, "Licence not found");

            for (Long id : List.of(approved, rejected)) {
                assertFails(ErrorCode.CONFLICT, () -> users.approveDoctor(id, FEE));
                assertFails(ErrorCode.CONFLICT, () -> users.rejectDoctor(id, "Again"));
            }
            assertEquals(1, events.all().size());
        }

        @Test
        void twoAdminsCannotApproveTheSameDoctorAtTheSameMoment() throws Exception {
            Long id = pendingDoctor("Test Doctor", "doctor@example.com").id();

            List<Throwable> errors = atTheSameMoment(6, () -> users.approveDoctor(id, FEE));

            assertEquals(5, errors.size());
            assertAllConflicts(errors);
            assertEquals(1, events.all().size());
        }

        @Test
        void onlyDoctorsCanBeApprovedOrRejected() {
            Long patient = patient("Patient", "patient@example.com").id();

            for (Long id : List.of(patient, UNKNOWN_ID)) {
                assertFails(ErrorCode.NOT_FOUND, () -> users.approveDoctor(id, FEE));
                assertFails(ErrorCode.NOT_FOUND, () -> users.rejectDoctor(id, "Not a doctor"));
            }
            assertEquals(AccountStatus.ACTIVE, users.getUser(patient).status());
        }
    }

    @Nested
    class DeactivateAccount {

        @Test
        void searchFindsAnyRoleByNameOrEmail() {
            UserDto alice = patient("Alice Tan", "a@example.com");
            UserDto bob = doctor("Bob Lim", "alice.fan@example.com");
            admin("Carol", "c@example.com");

            assertEquals(List.of(alice, bob), users.searchUsers("ALICE"));
            assertEquals(List.of(alice), users.searchUsers(" tan "));
            assertEquals(List.of(), users.searchUsers("nobody"));
        }

        @Test
        void searchTakesSpecialCharactersLiterally() {
            UserDto percent = patient("100% Real", "p@example.com");
            UserDto underscore = patient("Snake_Case", "s@example.com");
            UserDto mark = patient("Hello!", "m@example.com");
            UserDto backslash = patient("Back\\Slash", "b@example.com");

            assertEquals(List.of(percent), users.searchUsers("%"));
            assertEquals(List.of(underscore), users.searchUsers("_"));
            assertEquals(List.of(mark), users.searchUsers("!"));
            assertEquals(List.of(backslash), users.searchUsers("\\"));
        }

        @ParameterizedTest
        @NullSource
        @ValueSource(strings = " ")
        void anEmptySearchFindsEveryone(String keyword) {
            UserDto b = patient("B", "b@example.com");
            UserDto a = admin("A", "a@example.com");

            assertEquals(List.of(a, b), users.searchUsers(keyword));
        }

        @Test
        void aDeactivatedPatientIsSignedOutEverywhere() {
            Long admin = admin("Admin", "admin@example.com").id();
            Long patient = patient("Patient", "patient@example.com").id();
            String phone = auth.signIn("patient@example.com", PASSWORD).token();
            String laptop = auth.signIn("patient@example.com", PASSWORD).token();
            String adminToken = auth.signIn("admin@example.com", PASSWORD).token();

            users.deactivateAccount(patient, admin);

            assertEquals(AccountStatus.DEACTIVATED, users.getUser(patient).status());
            assertFails(ErrorCode.UNAUTHENTICATED, () -> auth.requireUser(phone));
            assertFails(ErrorCode.UNAUTHENTICATED, () -> auth.requireUser(laptop));
            assertEquals(admin, auth.requireUser(adminToken).userId());
            assertEquals(1, authTokens.count());
            assertEquals(List.of(), events.all());
        }

        @Test
        void aDeactivatedDoctorSendsOneEvent() {
            Long admin = admin("Admin", "admin@example.com").id();
            Long doctor = doctor("Doctor", "doctor@example.com").id();

            users.deactivateAccount(doctor, admin);

            assertEquals(List.of(new DoctorDeactivatedEvent(doctor)), events.all());
        }

        @Test
        void adminsCannotDeactivateThemselves() {
            Long admin = admin("Admin", "admin@example.com").id();

            assertFails(ErrorCode.FORBIDDEN, "your own", () -> users.deactivateAccount(admin, admin));
            assertEquals(AccountStatus.ACTIVE, users.getUser(admin).status());
        }

        @Test
        void onlyAnActiveAccountCanBeDeactivated() {
            Long admin = admin("Admin", "admin@example.com").id();
            Long pending = pendingDoctor("Pending", "pending@example.com").id();
            Long deactivated = doctor("Doctor", "doctor@example.com").id();
            users.deactivateAccount(deactivated, admin);
            events.clear();

            assertFails(ErrorCode.CONFLICT, () -> users.deactivateAccount(pending, admin));
            assertFails(ErrorCode.CONFLICT, () -> users.deactivateAccount(deactivated, admin));
            assertFails(ErrorCode.NOT_FOUND, () -> users.deactivateAccount(UNKNOWN_ID, admin));
            assertEquals(List.of(), events.all());
        }

        @Test
        void aDeactivatedAccountCanBeReactivated() {
            Long admin = admin("Admin", "admin@example.com").id();
            Long patient = patient("Patient", "patient@example.com").id();
            users.deactivateAccount(patient, admin);

            users.reactivateAccount(patient);

            assertEquals(AccountStatus.ACTIVE, users.getUser(patient).status());
            assertNotNull(auth.signIn("patient@example.com", PASSWORD).token());
        }

        @Test
        void otherAccountsCannotBeReactivated() {
            Long active = patient("Patient", "patient@example.com").id();
            Long pending = pendingDoctor("Pending", "pending@example.com").id();

            assertFails(ErrorCode.CONFLICT, () -> users.reactivateAccount(active));
            assertFails(ErrorCode.CONFLICT, () -> users.reactivateAccount(pending));
            assertFails(ErrorCode.NOT_FOUND, () -> users.reactivateAccount(UNKNOWN_ID));
            assertEquals(AccountStatus.PENDING, users.getUser(pending).status());
        }
    }

    @Nested
    class FindAccounts {

        @Test
        void thePatientListHasPatientsOfEveryStatusOnly() {
            Long admin = admin("Admin", "admin@example.com").id();
            doctor("Doctor", "doctor@example.com");
            UserDto active = patient("Alice Tan", "alice@example.com");
            Long closed = patient("Bob Lim", "bob@example.com").id();
            users.deactivateAccount(closed, admin);

            assertEquals(List.of(active, users.getUser(closed)), users.listPatients(null));
            assertEquals(List.of(users.getUser(closed)), users.listPatients("LIM"));
            assertEquals(List.of(active), users.listPatients("alice@"));
            assertEquals(List.of(), users.listPatients("doctor"));
        }

        @Test
        void noPatientsIsAnEmptyList() {
            assertEquals(List.of(), users.listPatients(""));
        }

        @Test
        void anUnknownAccountDoesNotExist() {
            assertFails(ErrorCode.NOT_FOUND, () -> users.getUser(UNKNOWN_ID));
        }

        @Test
        void severalAccountsComeInOneCall() {
            UserDto a = patient("A", "a@example.com");
            UserDto b = pendingDoctor("B", "b@example.com");

            assertEquals(List.of(a, b), users.getUsers(List.of(b.id(), UNKNOWN_ID, a.id(), a.id())));
            assertEquals(List.of(), users.getUsers(List.of()));
        }
    }

    private static void assertAllConflicts(List<Throwable> errors) {
        assertTrue(errors.stream().allMatch(e -> e instanceof MediConnectException known
                && known.getCode() == ErrorCode.CONFLICT), errors::toString);
    }
}
