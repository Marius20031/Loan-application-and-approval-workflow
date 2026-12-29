package com.loanworkflow.loan;

import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;

import com.loanworkflow.document.DocumentController;
import com.loanworkflow.document.DocumentTestConfig;
import com.loanworkflow.security.SecurityConfig;

@WebMvcTest({LoanController.class, DocumentController.class})
@Import({InMemoryLoanRepository.class, ApiExceptionHandler.class, SecurityConfig.class, DocumentTestConfig.class})
class LoanTypeTest extends LoanApiTestBase {

    @Test
    void aLoanWithoutATypeIsPersonal() throws Exception {
        postJson("/loans", "{\"amount\":1000}").andExpect(status().isCreated())
                .andExpect(jsonPath("$.loanType").value("PERSONAL"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"PERSONAL", "AUTO", "MORTGAGE", "BUSINESS"})
    void everyTypeIsKeptAndReturned(String type) throws Exception {
        String loan = postJson("/loans", "{\"amount\":1000,\"loanType\":\"" + type + "\"}")
                .andExpect(status().isCreated()).andExpect(jsonPath("$.loanType").value(type))
                .andReturn().getResponse().getHeader("Location");

        getAsStaff(loan).andExpect(jsonPath("$.loanType").value(type));
    }

    @Test
    void anUnknownTypeIsABadRequest() throws Exception {
        postJson("/loans", "{\"amount\":1000,\"loanType\":\"YACHT\"}").andExpect(status().isBadRequest());
    }
}
