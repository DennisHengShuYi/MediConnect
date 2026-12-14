package com.mediconnect.spring.user;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.Connection;
import java.sql.Statement;
import java.time.Duration;
import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import com.mediconnect.api.ErrorCode;
import com.mediconnect.api.dto.AccountStatus;
import com.mediconnect.api.dto.CreateDoctorAccountRequest;
import com.mediconnect.api.dto.CurrentUser;
import com.mediconnect.api.dto.Gender;
import com.mediconnect.api.dto.RegisterRequest;
import com.mediconnect.api.dto.Role;
import com.mediconnect.api.dto.SignInResult;
import com.mediconnect.api.dto.UserDto;
import com.mediconnect.spring.user.fake.FakeEmailSender.Email;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

class AuthServiceImplTest extends UserModuleTestBase {

    private static final String NEW_PASSWORD = "new-password-1";

    @Nested
    class SignIn {

        @ParameterizedTest
        @ValueSource(strings = {"patient@example.com", "PATIENT@Example.com", " patient@example.com "})
        void theRightDetailsGiveATokenAndTheRole(String email) {
            UserDto patient = patient("Test Patient", "patient@example.com");

            SignInResult result = auth.signIn(email, PASSWORD);

            assertEquals(patient.id(), result.userId());
            assertEquals(Role.PATIENT, result.role());
            assertEquals(new CurrentUser(patient.id(), "Test Patient", Role.PATIENT),
                    auth.requireUser(result.token()));
        }

        @ParameterizedTest
        @CsvSource({"patient@example.com, wrong-password", "nobody@example.com, test-password-1",
                "patient@example.com,", ", test-password-1", "patient@example.com, ''", "'', ''"})
        void wrongDetailsAlwaysGiveTheSameMessage(String email, String password) {
            patient("Test Patient", "patient@example.com");

            assertEquals("Incorrect email or password.",
                    assertFails(ErrorCode.UNAUTHENTICATED, () -> auth.signIn(email, password)).getMessage());
            assertEquals(0, authTokens.count());
        }

        @Test
        void aTooLongPasswordIsWrongEvenIfItsStartIsRight() {
            users.register(new RegisterRequest("Test", "long@example.com", "p".repeat(72),
                    "0123456789", Role.PATIENT, LocalDate.of(2000, 1, 31),
                    Gender.MALE, null, null, null));

            assertFails(ErrorCode.UNAUTHENTICATED, () -> auth.signIn("long@example.com", "p".repeat(73)));
        }

        @Test
        void anAccountThatIsNotActiveIsToldItsStatus() {
            Long admin = admin("Admin", "admin@example.com").id();
            pendingDoctor("Pending", "pending@example.com");
            users.rejectDoctor(pendingDoctor("Rejected", "rejected@example.com").id(), "Licence not found");
            users.deactivateAccount(patient("Closed", "closed@example.com").id(), admin);

            assertFails(ErrorCode.FORBIDDEN, "approve", () -> auth.signIn("pending@example.com", PASSWORD));
            assertFails(ErrorCode.FORBIDDEN, "rejected", () -> auth.signIn("rejected@example.com", PASSWORD));
            assertFails(ErrorCode.FORBIDDEN, "deactivated", () -> auth.signIn("closed@example.com", PASSWORD));
        }

        @Test
        void theStatusStaysHiddenWithoutTheRightPassword() {
            pendingDoctor("Pending", "pending@example.com");

            assertFails(ErrorCode.UNAUTHENTICATED, () -> auth.signIn("pending@example.com", "wrong-password"));
        }

        @Test
        void anAccountWithoutAPasswordCannotSignIn() {
            users.createDoctorAccount(new CreateDoctorAccountRequest("Doctor", "new@example.com", "0123456789"));

            assertFails(ErrorCode.UNAUTHENTICATED, () -> auth.signIn("new@example.com", PASSWORD));
            assertFails(ErrorCode.UNAUTHENTICATED, () -> auth.signIn("new@example.com", ""));
        }
    }

    @Nested
    class SignInWhileTheAccountChanges {

        @Test
        void theOldPasswordGivesNoTokenAfterAReset() {
            patient("Test Patient", "patient@example.com");
            String change = "password_hash = '" + Passwords.hash(NEW_PASSWORD) + "'";

            assertFails(ErrorCode.UNAUTHENTICATED, "Incorrect email or password", () -> signInDuring(change));
            assertEquals(0, authTokens.count());
        }

        @Test
        void aDeactivatedAccountGetsNoToken() {
            patient("Test Patient", "patient@example.com");

            assertFails(ErrorCode.FORBIDDEN, "deactivated", () -> signInDuring("status = 'DEACTIVATED'"));
            assertEquals(0, authTokens.count());
        }

        /** The change is saved after the sign-in has read the account, and before it has finished. */
        private void signInDuring(String change) throws Throwable {
            ExecutorService thread = Executors.newSingleThreadExecutor();
            try (Connection other = database.getConnection(); Statement statement = other.createStatement()) {
                other.setAutoCommit(false);
                statement.executeUpdate("UPDATE user_account SET " + change);
                Future<SignInResult> signIn = thread.submit(() -> auth.signIn("patient@example.com", PASSWORD));
                waitUntilDoneOrBlocked(signIn);
                other.commit();
                signIn.get();
            } catch (ExecutionException e) {
                throw e.getCause();
            } finally {
                thread.shutdownNow();
            }
        }

        private static void waitUntilDoneOrBlocked(Future<?> signIn) throws Exception {
            try {
                signIn.get(500, TimeUnit.MILLISECONDS);
            } catch (TimeoutException e) {
                // It waits for the other change, as it should.
            }
        }
    }

    @Nested
    class TokensAndSignOut {

        @Test
        void youCanSignInOnTwoDevicesAndSignOutOfOne() {
            patient("Test Patient", "patient@example.com");
            String phone = auth.signIn("patient@example.com", PASSWORD).token();
            String laptop = auth.signIn("patient@example.com", PASSWORD).token();
            assertNotEquals(phone, laptop);

            auth.signOut(phone);

            assertFails(ErrorCode.UNAUTHENTICATED, () -> auth.requireUser(phone));
            assertNotNull(auth.requireUser(laptop));
        }

        @Test
        void signingOutTwiceIsFine() {
            patient("Test Patient", "patient@example.com");
            String token = auth.signIn("patient@example.com", PASSWORD).token();

            auth.signOut(token);
            auth.signOut(token);
            auth.signOut(null);

            assertEquals(0, authTokens.count());
        }

        @ParameterizedTest
        @NullSource
        @ValueSource(strings = {"", " ", "made-up"})
        void aWrongTokenMeansPleaseSignIn(String token) {
            assertFails(ErrorCode.UNAUTHENTICATED, "sign in", () -> auth.requireUser(token));
            assertFails(ErrorCode.UNAUTHENTICATED, "sign in", () -> auth.requireRole(token, Role.ADMIN));
        }

        @Test
        void onlyTheAllowedRolesGetThrough() {
            patient("Test Patient", "patient@example.com");
            String token = auth.signIn("patient@example.com", PASSWORD).token();

            assertEquals(Role.PATIENT, auth.requireRole(token, Role.ADMIN, Role.PATIENT).role());
            assertFails(ErrorCode.FORBIDDEN, "not allowed", () -> auth.requireRole(token, Role.ADMIN));
            assertFails(ErrorCode.FORBIDDEN, "not allowed", () -> auth.requireRole(token));
        }

        @Test
        void aTokenStopsWorkingWhenTheAccountIsNotActive() {
            Long id = patient("Test Patient", "patient@example.com").id();
            String token = auth.signIn("patient@example.com", PASSWORD).token();
            UserAccount account = accounts.findById(id).orElseThrow();
            account.setStatus(AccountStatus.DEACTIVATED);
            accounts.save(account);

            assertFails(ErrorCode.UNAUTHENTICATED, () -> auth.requireUser(token));
        }

        @Test
        void theDatabaseDoesNotHoldTheRealToken() {
            patient("Test Patient", "patient@example.com");
            String token = auth.signIn("patient@example.com", PASSWORD).token();

            String saved = authTokens.findAll().get(0).getTokenHash();

            assertTrue(saved.matches("[0-9a-f]{64}"), saved);
            assertFails(ErrorCode.UNAUTHENTICATED, () -> auth.requireUser(saved));
            assertNotEquals(token, saved);
        }
    }

    @Nested
    class ResetPassword {

        private Email askForLink() throws InterruptedException {
            auth.requestPasswordReset("patient@example.com");
            return emails.next();
        }

        private void waitUntilTheSendingTimeIsSaved() throws InterruptedException {
            for (int i = 0; i < 100 && resetTokens.findAll().get(0).getSentAt() == null; i++) {
                Thread.sleep(20);
            }
        }

        @Test
        void aRegisteredEmailGetsOneLink() throws InterruptedException {
            patient("Test Patient", "patient@example.com");

            auth.requestPasswordReset(" PATIENT@example.com");

            Email email = emails.next();
            assertEquals("patient@example.com", email.to());
            assertTrue(email.subject().contains("password"), email.subject());
            assertTrue(email.text().contains("http://localhost:8080/user/reset-password.html#token="), email.text());
            assertTrue(email.text().contains("30 minutes"), email.text());
            assertTrue(emails.nothingSent());
            waitUntilTheSendingTimeIsSaved();
            assertNotNull(resetTokens.findAll().get(0).getSentAt());
            assertNotEquals(email.token(), resetTokens.findAll().get(0).getTokenHash());
        }

        @Test
        void anUnknownEmailGetsNothingAndNoError() throws InterruptedException {
            auth.requestPasswordReset("nobody@example.com");

            assertTrue(emails.nothingSent());
            assertEquals(0, resetTokens.count());
        }

        @ParameterizedTest
        @NullSource
        @ValueSource(strings = {"", "not-an-email"})
        void anEmailAddressIsNeeded(String email) {
            assertFails(ErrorCode.VALIDATION, "email", () -> auth.requestPasswordReset(email));
        }

        @Test
        void theNewPasswordReplacesTheOldOneAndEndsOldSignIns() throws InterruptedException {
            patient("Test Patient", "patient@example.com");
            String oldToken = auth.signIn("patient@example.com", PASSWORD).token();

            auth.resetPassword(askForLink().token(), NEW_PASSWORD, NEW_PASSWORD);

            assertFails(ErrorCode.UNAUTHENTICATED, () -> auth.requireUser(oldToken));
            assertFails(ErrorCode.UNAUTHENTICATED, () -> auth.signIn("patient@example.com", PASSWORD));
            assertNotNull(auth.signIn("patient@example.com", NEW_PASSWORD).token());
        }

        @Test
        void aLinkWorksOnceAndEndsOlderLinks() throws InterruptedException {
            patient("Test Patient", "patient@example.com");
            String older = askForLink().token();
            String newer = askForLink().token();

            auth.resetPassword(newer, NEW_PASSWORD, NEW_PASSWORD);

            assertFails(ErrorCode.VALIDATION, "new link", () -> auth.resetPassword(newer, PASSWORD, PASSWORD));
            assertFails(ErrorCode.VALIDATION, "new link", () -> auth.resetPassword(older, PASSWORD, PASSWORD));
            assertNotNull(auth.signIn("patient@example.com", NEW_PASSWORD).token());
        }

        @Test
        void aLinkWorksFor30Minutes() throws InterruptedException {
            patient("Test Patient", "patient@example.com");
            String token = askForLink().token();

            clock.moveForward(Duration.ofMinutes(31));
            assertFails(ErrorCode.VALIDATION, "new link",
                    () -> auth.resetPassword(token, NEW_PASSWORD, NEW_PASSWORD));

            clock.moveForward(Duration.ofMinutes(29));
            auth.resetPassword(token, NEW_PASSWORD, NEW_PASSWORD);
            assertNotNull(auth.signIn("patient@example.com", NEW_PASSWORD).token());
        }

        @ParameterizedTest
        @NullSource
        @ValueSource(strings = {"", "made-up"})
        void aMadeUpLinkIsRefused(String token) {
            assertFails(ErrorCode.VALIDATION, "new link",
                    () -> auth.resetPassword(token, NEW_PASSWORD, NEW_PASSWORD));
        }

        @Test
        void aTypingMistakeDoesNotUseUpTheLink() throws InterruptedException {
            patient("Test Patient", "patient@example.com");
            String token = askForLink().token();

            assertFails(ErrorCode.VALIDATION, "do not match",
                    () -> auth.resetPassword(token, NEW_PASSWORD, "something-else"));
            assertFails(ErrorCode.VALIDATION, "password", () -> auth.resetPassword(token, "short", "short"));

            auth.resetPassword(token, NEW_PASSWORD, NEW_PASSWORD);
            assertNotNull(auth.signIn("patient@example.com", NEW_PASSWORD).token());
        }

        @Test
        void theSameLinkCannotBeUsedTwiceAtTheSameMoment() throws Exception {
            patient("Test Patient", "patient@example.com");
            String token = askForLink().token();

            List<Throwable> errors = atTheSameMoment(6,
                    () -> auth.resetPassword(token, NEW_PASSWORD, NEW_PASSWORD));

            assertEquals(5, errors.size(), errors::toString);
        }

        @Test
        void aBrokenMailServerGivesNoError() throws InterruptedException {
            patient("Test Patient", "patient@example.com");
            emails.turnOff();

            auth.requestPasswordReset("patient@example.com");

            assertTrue(emails.nothingSent());
            assertNull(resetTokens.findAll().get(0).getSentAt());
        }
    }
}
