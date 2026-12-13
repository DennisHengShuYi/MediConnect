package com.mediconnect.spring.user;

import static org.hamcrest.Matchers.aMapWithSize;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;

import com.mediconnect.api.IAuthService;
import com.mediconnect.api.IUserService;
import com.mediconnect.api.dto.AccountStatus;
import com.mediconnect.api.dto.Gender;
import com.mediconnect.api.dto.RegisterRequest;
import com.mediconnect.api.dto.Role;
import com.mediconnect.api.dto.SignInResult;
import com.mediconnect.api.dto.UserDto;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

/** Checks the addresses with a fake service. ApiErrorHandlerTest and UserModuleIT check the errors. */
class AuthControllerTest {

    private final IUserService users = mock(IUserService.class);
    private final IAuthService auth = mock(IAuthService.class);
    private final MockMvc web = MockMvcBuilders.standaloneSetup(new AuthController(users, auth)).build();

    private static MockHttpServletRequestBuilder postJson(String address, String json) {
        return post(address).contentType(MediaType.APPLICATION_JSON).content(json);
    }

    @Test
    void registerAnswers201WithTheAccount() throws Exception {
        RegisterRequest request = new RegisterRequest("Test", "a@example.com", "test-password-1", "0123456789",
                Role.PATIENT, LocalDate.of(2000, 1, 31), Gender.FEMALE, null, null, null);
        when(users.register(request)).thenReturn(new UserDto(5L, "Test", "a@example.com", "0123456789", null,
                Role.PATIENT, AccountStatus.ACTIVE, LocalDate.of(2000, 1, 31), Gender.FEMALE));

        web.perform(postJson("/api/auth/register", """
                {"name": "Test", "email": "a@example.com", "password": "test-password-1",
                 "contactNumber": "0123456789", "role": "PATIENT", "dateOfBirth": "2000-01-31",
                 "gender": "FEMALE"}"""))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(5))
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.password").doesNotExist());
    }

    @Test
    void signInAnswers200WithTheToken() throws Exception {
        when(auth.signIn("a@example.com", "test-password-1")).thenReturn(new SignInResult("abc", 5L, Role.PATIENT));

        web.perform(postJson("/api/auth/sign-in", """
                {"email": "a@example.com", "password": "test-password-1"}"""))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", aMapWithSize(3)))
                .andExpect(jsonPath("$.token").value("abc"))
                .andExpect(jsonPath("$.userId").value(5))
                .andExpect(jsonPath("$.role").value("PATIENT"));
    }

    @Test
    void signOutAnswers204AndDeletesTheTokenInTheHeader() throws Exception {
        web.perform(post("/api/auth/sign-out").header("Authorization", "Bearer abc"))
                .andExpect(status().isNoContent())
                .andExpect(content().string(""));

        verify(auth).signOut("abc");
    }

    @Test
    void forgotPasswordAlwaysGivesTheSameMessage() throws Exception {
        web.perform(postJson("/api/auth/forgot-password", """
                {"email": "a@example.com"}"""))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("If this email address is registered, a link is on its way. "
                        + "If nothing arrives, please try again later."));

        verify(auth).requestPasswordReset("a@example.com");
    }

    @Test
    void resetPasswordAnswers204() throws Exception {
        web.perform(postJson("/api/auth/reset-password", """
                {"token": "xyz", "newPassword": "new-password-1", "confirmPassword": "new-password-2"}"""))
                .andExpect(status().isNoContent());

        verify(auth).resetPassword("xyz", "new-password-1", "new-password-2");
    }

    @Test
    void brokenJsonNeverReachesTheService() throws Exception {
        web.perform(postJson("/api/auth/sign-in", "{")).andExpect(status().isBadRequest());
        web.perform(postJson("/api/auth/register", "{\"role\": \"NURSE\"}")).andExpect(status().isBadRequest());

        verifyNoInteractions(auth, users);
    }

    @Test
    void otherActionsAreNotSupported() throws Exception {
        web.perform(get("/api/auth/sign-in"))
                .andExpect(status().isMethodNotAllowed());

        verify(auth, never()).signIn(any(), any());
    }
}
