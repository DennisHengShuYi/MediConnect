package com.mediconnect.spring.user;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.util.List;
import java.util.stream.Stream;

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
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

/** Checks the addresses with fake services. "admin-token" is an admin, and "patient-token" is a patient. */
class UserControllerTest {

    private static final long ADMIN_ID = 1;
    private static final long PATIENT_ID = 5;

    private final IUserService users = mock(IUserService.class);
    private final IAuthService auth = mock(IAuthService.class);
    private final MockMvc web = MockMvcBuilders.standaloneSetup(new UserController(users, auth)).build();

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

    private static MockHttpServletRequestBuilder as(String token, MockHttpServletRequestBuilder request) {
        return request.header("Authorization", "Bearer " + token);
    }

    private static MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder request, String json) {
        return request.contentType(MediaType.APPLICATION_JSON).content(json);
    }

    @Test
    void anyoneSignedInCanSeeTheirProfile() throws Exception {
        when(users.getUser(PATIENT_ID)).thenReturn(account(PATIENT_ID, "Test Patient"));

        web.perform(as("patient-token", get("/api/users/me")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Test Patient"));
    }

    @Test
    void youCanOnlyChangeYourOwnProfile() throws Exception {
        UpdateProfileRequest request = new UpdateProfileRequest("New", "n@example.com", "0123456789", "1 Street");
        when(users.updateProfile(PATIENT_ID, request)).thenReturn(account(PATIENT_ID, "New"));

        web.perform(json(as("patient-token", put("/api/users/me")), """
                {"id": 1, "userId": 1, "role": "ADMIN", "name": "New", "email": "n@example.com",
                 "contactNumber": "0123456789", "address": "1 Street"}"""))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(PATIENT_ID));

        verify(users).updateProfile(PATIENT_ID, request);
    }

    @Test
    void anAdminCanAddAnAdmin() throws Exception {
        CreateAdminRequest request =
                new CreateAdminRequest("New", "n@example.com", "test-password-1", "0123456789");
        when(users.createAdmin(request)).thenReturn(account(9, "New"));

        web.perform(json(as("admin-token", post("/api/users/admins")), """
                {"name": "New", "email": "n@example.com", "password": "test-password-1",
                 "contactNumber": "0123456789"}"""))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(9));
    }

    @Test
    void anAdminCanApproveOrReject() throws Exception {
        when(users.listPendingDoctors()).thenReturn(
                List.of(new PendingDoctorDto(7L, "Doctor", "d@example.com", "Cardiology", "MBBS", "MMC-1")));
        when(users.approveDoctor(eq(7L), any())).thenReturn(account(7, "Doctor"));
        when(users.rejectDoctor(8L, "Not found")).thenReturn(account(8, "Doctor"));

        web.perform(as("admin-token", get("/api/users/pending-doctors")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].licenceNumber").value("MMC-1"));
        web.perform(json(as("admin-token", post("/api/users/7/approve")), "{\"consultationFee\": 250.50}"))
                .andExpect(status().isOk());
        web.perform(json(as("admin-token", post("/api/users/8/reject")), "{\"reason\": \"Not found\"}"))
                .andExpect(status().isOk());

        verify(users).approveDoctor(7L, new BigDecimal("250.50"));
    }

    @Test
    void anAdminCanSearchDeactivateAndReactivate() throws Exception {
        when(users.searchUsers("tan & co")).thenReturn(List.of(account(6, "Tan & Co")));

        web.perform(as("admin-token", get("/api/users").param("search", "tan & co")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].name").value("Tan & Co"));
        web.perform(as("admin-token", post("/api/users/6/deactivate"))).andExpect(status().isNoContent());
        web.perform(as("admin-token", post("/api/users/6/reactivate"))).andExpect(status().isNoContent());

        verify(users).deactivateAccount(6L, ADMIN_ID);
        verify(users).reactivateAccount(6L);
    }

    @Test
    void anAdminCanListPatientsWithAndWithoutASearch() throws Exception {
        when(users.listPatients(null)).thenReturn(List.of(account(6, "Everyone")));
        when(users.listPatients("tan")).thenReturn(List.of(account(7, "Tan")));

        web.perform(as("admin-token", get("/api/users/patients")))
                .andExpect(jsonPath("$[0].name").value("Everyone"));
        web.perform(as("admin-token", get("/api/users/patients").param("search", "tan")))
                .andExpect(jsonPath("$[0].name").value("Tan"));
    }

    static Stream<Arguments> everyAdminAddress() {
        return Stream.of(
                Arguments.of("GET", "/api/users"),
                Arguments.of("GET", "/api/users/patients"),
                Arguments.of("GET", "/api/users/pending-doctors"),
                Arguments.of("POST", "/api/users/admins"),
                Arguments.of("POST", "/api/users/7/approve"),
                Arguments.of("POST", "/api/users/7/reject"),
                Arguments.of("POST", "/api/users/7/deactivate"),
                Arguments.of("POST", "/api/users/7/reactivate"));
    }

    private static MockHttpServletRequestBuilder request(String method, String address) {
        return method.equals("GET") ? get(address) : json(post(address), "{}");
    }

    @ParameterizedTest
    @MethodSource("everyAdminAddress")
    void aPatientCannotUseAdminAddresses(String method, String address) {
        MediConnectException e = assertInstanceOf(MediConnectException.class, assertThrows(Exception.class,
                () -> web.perform(as("patient-token", request(method, address)))).getCause());

        assertEquals(ErrorCode.FORBIDDEN, e.getCode());
        verifyNoInteractions(users);
    }

    /** Spring answers 400 here. In the app, ApiErrorHandler turns it into 401, see UserModuleIT. */
    @ParameterizedTest
    @MethodSource("everyAdminAddress")
    void nothingWorksWithoutAToken(String method, String address) throws Exception {
        web.perform(request(method, address)).andExpect(status().isBadRequest());

        verifyNoInteractions(users, auth);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "Bearer", "Bearer ", "Basic abc", "abc"})
    void theHeaderNeedsABearerToken(String header) {
        MediConnectException e = assertInstanceOf(MediConnectException.class, assertThrows(Exception.class,
                () -> web.perform(get("/api/users/me").header("Authorization", header))).getCause());

        assertEquals(ErrorCode.UNAUTHENTICATED, e.getCode());
        verifyNoInteractions(users);
    }
}
