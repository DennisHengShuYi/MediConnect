package com.mediconnect.osgi.user;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import com.mediconnect.api.ErrorCode;
import com.mediconnect.api.IAuthService;
import com.mediconnect.api.IUserService;
import com.mediconnect.api.MediConnectException;
import com.mediconnect.api.dto.AccountStatus;
import com.mediconnect.api.dto.CreateAdminRequest;
import com.mediconnect.api.dto.CurrentUser;
import com.mediconnect.api.dto.PendingDoctorDto;
import com.mediconnect.api.dto.Role;
import com.mediconnect.api.dto.UpdateProfileRequest;
import com.mediconnect.api.dto.UserDto;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

/** Checks the addresses with fake services. "admin-token" is an admin, and "patient-token" is a patient. */
class UserServletTest extends ServletTestBase {

    private static final long ADMIN_ID = 1;
    private static final long PATIENT_ID = 5;

    private final IUserService users = mock(IUserService.class);
    private final IAuthService auth = mock(IAuthService.class);
    private final UserServlet servlet = new UserServlet(users, auth);

    @BeforeEach
    void knowTwoPeople() {
        CurrentUser admin = new CurrentUser(ADMIN_ID, "Test Admin", Role.ADMIN);
        when(auth.requireUser("admin-token")).thenReturn(admin);
        when(auth.requireRole("admin-token", Role.ADMIN)).thenReturn(admin);
        when(auth.requireUser("patient-token")).thenReturn(new CurrentUser(PATIENT_ID, "Test Patient", Role.PATIENT));
        when(auth.requireRole("patient-token", Role.ADMIN))
                .thenThrow(new MediConnectException(ErrorCode.FORBIDDEN, "You are not allowed to do this."));
    }

    private static UserDto account(long id, String name) {
        return new UserDto(id, name, "a@example.com", "0123456789", null, Role.PATIENT, AccountStatus.ACTIVE,
                null, null);
    }

    private Answer as(String token, String method, String path, String json) throws Exception {
        return send(servlet, method, path, "Bearer " + token, json, Map.of());
    }

    private Answer search(String path, String text) throws Exception {
        return send(servlet, "GET", path, "Bearer admin-token", null, Map.of("search", text));
    }

    @Test
    void anyoneSignedInCanSeeTheirProfile() throws Exception {
        when(users.getUser(PATIENT_ID)).thenReturn(account(PATIENT_ID, "Test Patient"));

        Answer answer = as("patient-token", "GET", "/me", null);

        assertEquals(200, answer.status());
        assertEquals("Test Patient", answer.json().get("name").asText());
    }

    @Test
    void youCanOnlyChangeYourOwnProfile() throws Exception {
        UpdateProfileRequest request = new UpdateProfileRequest("New", "n@example.com", "0123456789", "1 Street");
        when(users.updateProfile(PATIENT_ID, request)).thenReturn(account(PATIENT_ID, "New"));

        Answer answer = as("patient-token", "PUT", "/me", """
                {"id": 1, "userId": 1, "role": "ADMIN", "name": "New", "email": "n@example.com",
                 "contactNumber": "0123456789", "address": "1 Street"}""");

        assertEquals(200, answer.status());
        assertEquals(PATIENT_ID, answer.json().get("id").asLong());
        verify(users).updateProfile(PATIENT_ID, request);
    }

    @Test
    void anAdminCanAddAnAdmin() throws Exception {
        CreateAdminRequest request =
                new CreateAdminRequest("New", "n@example.com", "test-password-1", "0123456789");
        when(users.createAdmin(request)).thenReturn(account(9, "New"));

        Answer answer = as("admin-token", "POST", "/admins", """
                {"name": "New", "email": "n@example.com", "password": "test-password-1",
                 "contactNumber": "0123456789"}""");

        assertEquals(201, answer.status());
        assertEquals(9, answer.json().get("id").asInt());
    }

    @Test
    void anAdminCanApproveOrReject() throws Exception {
        when(users.listPendingDoctors()).thenReturn(
                List.of(new PendingDoctorDto(7L, "Doctor", "d@example.com", "Cardiology", "MBBS", "MMC-1")));
        when(users.approveDoctor(eq(7L), any())).thenReturn(account(7, "Doctor"));
        when(users.rejectDoctor(8L, "Not found")).thenReturn(account(8, "Doctor"));

        Answer pending = as("admin-token", "GET", "/pending-doctors", null);
        assertEquals(200, pending.status());
        assertEquals("MMC-1", pending.json().get(0).get("licenceNumber").asText());
        assertEquals(200, as("admin-token", "POST", "/7/approve", "{\"consultationFee\": 250.50}").status());
        assertEquals(200, as("admin-token", "POST", "/8/reject", "{\"reason\": \"Not found\"}").status());

        verify(users).approveDoctor(7L, new BigDecimal("250.50"));
    }

    @Test
    void anAdminCanSearchDeactivateAndReactivate() throws Exception {
        when(users.searchUsers("tan & co")).thenReturn(List.of(account(6, "Tan & Co")));

        Answer found = search(null, "tan & co");
        assertEquals(200, found.status());
        assertEquals("Tan & Co", found.json().get(0).get("name").asText());
        assertEquals(204, as("admin-token", "POST", "/6/deactivate", null).status());
        assertEquals(204, as("admin-token", "POST", "/6/reactivate", null).status());

        verify(users).deactivateAccount(6L, ADMIN_ID);
        verify(users).reactivateAccount(6L);
    }

    @Test
    void anAdminCanListPatientsWithAndWithoutASearch() throws Exception {
        when(users.listPatients(null)).thenReturn(List.of(account(6, "Everyone")));
        when(users.listPatients("tan")).thenReturn(List.of(account(7, "Tan")));

        assertEquals("Everyone",
                as("admin-token", "GET", "/patients", null).json().get(0).get("name").asText());
        assertEquals("Tan", search("/patients", "tan").json().get(0).get("name").asText());
    }

    @ParameterizedTest
    @CsvSource({"GET,", "GET,/patients", "GET,/pending-doctors", "POST,/admins", "POST,/7/approve", "POST,/7/reject",
            "POST,/7/deactivate", "POST,/7/reactivate"})
    void adminAddressesNeedAnAdmin(String method, String path) throws Exception {
        as("patient-token", method, path, "{}").assertError(403, "FORBIDDEN");
        send(servlet, method, path, null, "{}", Map.of()).assertError(401, "UNAUTHENTICATED");

        verifyNoInteractions(users);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "Bearer", "Bearer ", "Basic abc", "abc"})
    void theHeaderNeedsABearerToken(String header) throws Exception {
        send(servlet, "GET", "/me", header, null, Map.of()).assertError(401, "UNAUTHENTICATED");
        send(servlet, "PUT", "/me", header, "{}", Map.of()).assertError(401, "UNAUTHENTICATED");

        verifyNoInteractions(users);
    }

    @ParameterizedTest
    @CsvSource({"GET,/unknown", "GET,/7/approve", "POST,", "POST,/7", "POST,/7/unknown", "POST,/7/approve/now",
            "POST,/me", "PUT,", "PUT,/7"})
    void unknownAddressesAnswer404(String method, String path) throws Exception {
        as("admin-token", method, path, "{}").assertError(404, "NOT_FOUND");

        verifyNoInteractions(users);
    }

    @Test
    void aWrongIdOrABrokenRequestIsRefused() throws Exception {
        as("admin-token", "POST", "/abc/deactivate", null).assertError(400, "VALIDATION");
        as("admin-token", "POST", "/7/approve", "{").assertError(400, "VALIDATION");
        as("admin-token", "DELETE", "/7", null).assertError(405, "METHOD_NOT_ALLOWED");

        verifyNoInteractions(users);
    }
}
