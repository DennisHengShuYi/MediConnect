package com.mediconnect.osgi.user;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.util.Map;

import com.mediconnect.api.IAuthService;
import com.mediconnect.api.IUserService;
import com.mediconnect.api.dto.AccountStatus;
import com.mediconnect.api.dto.Gender;
import com.mediconnect.api.dto.RegisterRequest;
import com.mediconnect.api.dto.Role;
import com.mediconnect.api.dto.SignInResult;
import com.mediconnect.api.dto.UserDto;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** Checks the addresses with a fake service. */
class AuthServletTest extends ServletTestBase {

    private final IUserService users = mock(IUserService.class);
    private final IAuthService auth = mock(IAuthService.class);
    private final AuthServlet servlet = new AuthServlet(users, auth);

    private Answer post(String path, String json) throws Exception {
        return send(servlet, "POST", path, null, json, Map.of());
    }

    @Test
    void registerAnswers201WithTheAccount() throws Exception {
        RegisterRequest request = new RegisterRequest("Test", "a@example.com", "test-password-1", "0123456789",
                Role.PATIENT, LocalDate.of(2000, 1, 31), Gender.FEMALE, null, null, null);
        when(users.register(request)).thenReturn(new UserDto(5L, "Test", "a@example.com", "0123456789", null,
                Role.PATIENT, AccountStatus.ACTIVE, LocalDate.of(2000, 1, 31), Gender.FEMALE));

        Answer answer = post("/register", """
                {"name": "Test", "email": "a@example.com", "password": "test-password-1",
                 "contactNumber": "0123456789", "role": "PATIENT", "dateOfBirth": "2000-01-31",
                 "gender": "FEMALE"}""");

        assertEquals(201, answer.status());
        assertEquals(5, answer.json().get("id").asInt());
        assertEquals("ACTIVE", answer.json().get("status").asText());
        assertFalse(answer.json().has("password"));
    }

    @Test
    void signInAnswers200WithTheToken() throws Exception {
        when(auth.signIn("a@example.com", "test-password-1")).thenReturn(new SignInResult("abc", 5L, Role.PATIENT));

        Answer answer = post("/sign-in", """
                {"email": "a@example.com", "password": "test-password-1"}""");

        assertEquals(200, answer.status());
        assertEquals("{\"token\":\"abc\",\"userId\":5,\"role\":\"PATIENT\"}", answer.body());
    }

    @Test
    void signOutAnswers204AndDeletesTheTokenInTheHeader() throws Exception {
        Answer answer = send(servlet, "POST", "/sign-out", "Bearer abc", null, Map.of());

        assertEquals(204, answer.status());
        assertEquals("", answer.body());
        verify(auth).signOut("abc");
    }

    @Test
    void signOutNeedsAToken() throws Exception {
        post("/sign-out", null).assertError(401, "UNAUTHENTICATED");

        verifyNoInteractions(auth);
    }

    @Test
    void forgotPasswordAlwaysGivesTheSameMessage() throws Exception {
        Answer answer = post("/forgot-password", "{\"email\": \"a@example.com\"}");

        assertEquals(200, answer.status());
        assertEquals("{\"message\":\"If this email address is registered, a link is on its way. "
                + "If nothing arrives, please try again later.\"}", answer.body());
        verify(auth).requestPasswordReset("a@example.com");
    }

    @Test
    void resetPasswordAnswers204() throws Exception {
        Answer answer = post("/reset-password", """
                {"token": "xyz", "newPassword": "new-password-1", "confirmPassword": "new-password-2"}""");

        assertEquals(204, answer.status());
        verify(auth).resetPassword("xyz", "new-password-1", "new-password-2");
    }

    @Test
    void brokenJsonNeverReachesTheService() throws Exception {
        post("/sign-in", "{").assertError(400, "VALIDATION");
        post("/register", "{\"role\": \"NURSE\"}").assertError(400, "VALIDATION");

        verifyNoInteractions(auth, users);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "/", "/unknown", "/sign-in/5"})
    void unknownAddressesAnswer404(String path) throws Exception {
        post(path, "{}").assertError(404, "NOT_FOUND");

        verifyNoInteractions(auth, users);
    }

    @Test
    void otherActionsAreNotSupported() throws Exception {
        send(servlet, "GET", "/sign-in", null, null, Map.of()).assertError(405, "METHOD_NOT_ALLOWED");

        verifyNoInteractions(auth);
    }
}
