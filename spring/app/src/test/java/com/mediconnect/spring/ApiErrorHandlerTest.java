package com.mediconnect.spring;

import static org.hamcrest.Matchers.aMapWithSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.mediconnect.api.ErrorCode;
import com.mediconnect.api.MediConnectException;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.RequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

/** Checks the error format with a small controller that exists only here. */
class ApiErrorHandlerTest {

    record Visit(@NotBlank String reason) {
    }

    @RestController
    static class VisitController {

        @GetMapping("/fail/{code}")
        void fail(@PathVariable ErrorCode code) {
            throw new MediConnectException(code, "The reason.");
        }

        @GetMapping("/crash")
        void crash() {
            throw new IllegalStateException("password=secret");
        }

        @GetMapping("/visits/{id}")
        Long get(@PathVariable Long id) {
            return id;
        }

        @GetMapping("/signed-in")
        void signedIn(@RequestHeader("Authorization") String token) {
        }

        @GetMapping("/other-header")
        void otherHeader(@RequestHeader("X-Other") String value) {
        }

        @PostMapping("/visits")
        void add(@Valid @RequestBody Visit visit) {
        }
    }

    private final MockMvc web = MockMvcBuilders.standaloneSetup(new VisitController())
            .setControllerAdvice(new ApiErrorHandler())
            .build();

    @ParameterizedTest
    @EnumSource(ErrorCode.class)
    void answersWithTheStatusOfTheErrorCode(ErrorCode code) throws Exception {
        assertError(get("/fail/" + code), code.httpStatus(), code.name(), "The reason.");
    }

    @Test
    void rejectsBrokenJson() throws Exception {
        assertError(post("/visits").contentType(MediaType.APPLICATION_JSON).content("{\"reason\":"),
                400, "VALIDATION", "The request body is not valid JSON for this request.");
    }

    @Test
    void namesTheFieldThatIsMissing() throws Exception {
        assertError(post("/visits").contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\" \"}"),
                400, "VALIDATION", "reason must not be blank");
    }

    @Test
    void rejectsAnIdThatIsNotANumber() throws Exception {
        assertError(get("/visits/abc"), 400, "VALIDATION", "The request is not valid.");
    }

    @Test
    void asksToSignInWhenTheTokenIsMissing() throws Exception {
        assertError(get("/signed-in"), 401, "UNAUTHENTICATED", "Please sign in.");
    }

    @Test
    void rejectsARequestWithoutAnotherHeader() throws Exception {
        assertError(get("/other-header"), 400, "VALIDATION", "The request is not valid.");
    }

    @Test
    void rejectsAnActionTheAddressDoesNotSupport() throws Exception {
        assertError(delete("/visits"), 405, "METHOD_NOT_ALLOWED", "DELETE is not supported here.");
    }

    @Test
    void hidesTheDetailsOfAnUnexpectedError() throws Exception {
        assertError(get("/crash"), 500, "INTERNAL_SERVER_ERROR", "Something went wrong. Please try again.");
    }

    private void assertError(RequestBuilder request, int status, String code, String message) throws Exception {
        web.perform(request)
                .andExpect(status().is(status))
                .andExpect(jsonPath("$", aMapWithSize(2)))
                .andExpect(jsonPath("$.code").value(code))
                .andExpect(jsonPath("$.message").value(message));
    }
}
