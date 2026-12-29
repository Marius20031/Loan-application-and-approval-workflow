package com.loanworkflow.loan;

import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;

import com.loanworkflow.document.DocumentController;
import com.loanworkflow.document.DocumentTestConfig;
import com.loanworkflow.security.SecurityConfig;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

@WebMvcTest({LoanController.class, DocumentController.class})
@Import({InMemoryLoanRepository.class, ApiExceptionHandler.class, SecurityConfig.class, DocumentTestConfig.class})
class LoanControllerTest {

    @Autowired
    private MockMvc mvc;

    private ResultActions create(String json) throws Exception {
        return mvc.perform(post("/loans").with(user("carol").roles("APPLICANT")).contentType(MediaType.APPLICATION_JSON).content(json));
    }

    private String createAndGetLocation(String json) throws Exception {
        return create(json).andReturn().getResponse().getHeader("Location");
    }

    @Test
    void createsLoanAsSubmitted() throws Exception {
        create("{\"applicant\":\"carol\",\"amount\":5000}")
                .andExpect(status().isCreated())
                .andExpect(header().exists("Location"))
                .andExpect(jsonPath("$.status").value("SUBMITTED"))
                .andExpect(jsonPath("$.amount").value(5000));
    }

    @Test
    void rejectsZeroAmount() throws Exception {
        create("{\"applicant\":\"carol\",\"amount\":0}").andExpect(status().isBadRequest());
    }

    @Test
    void theApplicantComesFromTheSessionNotFromTheBody() throws Exception {
        create("{\"applicant\":\"somebody-else\",\"amount\":5000}")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.applicant").value("carol"));
    }

    @Test
    void theAmountIsRequired() throws Exception {
        create("{}").andExpect(status().isBadRequest());
    }

    @Test
    void createdLoanCanBeFetchedWithTheLocationHeader() throws Exception {
        String location = createAndGetLocation("{\"applicant\":\"carol\",\"amount\":5000}");

        mvc.perform(get(location).with(user("carol").roles("APPLICANT")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUBMITTED"))
                .andExpect(jsonPath("$.amount").value(5000));
    }

    @Test
    void twoLoansGetDifferentLocations() throws Exception {
        assertNotEquals(
                createAndGetLocation("{\"applicant\":\"carol\",\"amount\":5000}"),
                createAndGetLocation("{\"applicant\":\"carol\",\"amount\":5000}"));
    }

    @Test
    void unknownLoanIsNotFound() throws Exception {
        mvc.perform(get("/loans/does-not-exist").with(user("olga").roles("OFFICER"))).andExpect(status().isNotFound());
    }
}
