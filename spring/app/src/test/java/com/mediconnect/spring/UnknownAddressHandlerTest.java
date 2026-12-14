package com.mediconnect.spring;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import jakarta.servlet.RequestDispatcher;

import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

/** The web server sends a request here when nothing else answered it. */
class UnknownAddressHandlerTest {

    private final MockMvc web = MockMvcBuilders.standaloneSetup(new UnknownAddressHandler()).build();

    private void assertAnswer(int status, String json) throws Exception {
        web.perform(post("/error").requestAttr(RequestDispatcher.ERROR_STATUS_CODE, status))
                .andExpect(status().is(status))
                .andExpect(content().json(json, true));
    }

    @Test
    void anUnknownAddressUsesTheAgreedFormat() throws Exception {
        assertAnswer(404, "{\"code\": \"NOT_FOUND\", \"message\": \"This address does not exist.\"}");
    }

    @Test
    void otherProblemsUseTheAgreedFormatWithoutDetails() throws Exception {
        assertAnswer(400, "{\"code\": \"VALIDATION\", \"message\": \"The request is not valid.\"}");
        assertAnswer(500, "{\"code\": \"INTERNAL_SERVER_ERROR\", "
                + "\"message\": \"Something went wrong. Please try again.\"}");
    }

    @Test
    void openingTheErrorAddressYourselfIsAnUnknownAddress() throws Exception {
        web.perform(post("/error")).andExpect(status().isNotFound());
    }
}
