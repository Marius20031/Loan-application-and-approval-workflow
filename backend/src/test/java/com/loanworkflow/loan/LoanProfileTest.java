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
class LoanProfileTest extends LoanApiTestBase {

    private static final String FIGURES =
            "\"monthlyIncome\":5000,\"monthlyDebt\":500,\"yearsEmployed\":5,\"missedPayments\":0";

    private String loanWithFigures() throws Exception {
        return postJson("/loans", "{\"amount\":5000," + FIGURES + "}").andExpect(status().isCreated())
                .andReturn().getResponse().getHeader("Location");
    }

    @Test
    void theFiguresOfTheCustomerAreKeptWithTheLoan() throws Exception {
        getAsStaff(loanWithFigures())
                .andExpect(jsonPath("$.profile.monthlyIncome").value(5000))
                .andExpect(jsonPath("$.profile.monthlyDebt").value(500))
                .andExpect(jsonPath("$.profile.yearsEmployed").value(5))
                .andExpect(jsonPath("$.profile.missedPayments").value(0));
    }

    @Test
    void aLoanWithoutFiguresHasNoProfile() throws Exception {
        getAsStaff(createLoan("5000")).andExpect(jsonPath("$.profile").doesNotExist());
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "\"monthlyIncome\":5000",
            "\"monthlyIncome\":5000,\"monthlyDebt\":500,\"yearsEmployed\":5",
            "\"monthlyIncome\":0,\"monthlyDebt\":500,\"yearsEmployed\":5,\"missedPayments\":0",
            "\"monthlyIncome\":5000,\"monthlyDebt\":-1,\"yearsEmployed\":5,\"missedPayments\":0",
            "\"monthlyIncome\":5000,\"monthlyDebt\":500,\"yearsEmployed\":1.5,\"missedPayments\":0"})
    void partialOrWrongFiguresAreRefused(String figures) throws Exception {
        postJson("/loans", "{\"amount\":5000," + figures + "}").andExpect(status().isBadRequest());
    }

    @Test
    void theOfficerScoresWithoutTypingAnything() throws Exception {
        String loan = loanWithFigures();
        postEmpty(loan + "/documents");

        postEmpty(loan + "/score")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SCORED"))
                .andExpect(jsonPath("$.score").exists());
    }

    @Test
    void figuresInTheBodyReplaceTheOnesOfTheCustomer() throws Exception {
        String loan = loanWithFigures();
        postEmpty(loan + "/documents");

        // the customer said a good income, the documents say otherwise: a high risk rejects the loan
        postJson(loan + "/score", BAD_PROFILE).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("REJECTED"));
        getAsStaff(loan).andExpect(jsonPath("$.profile.monthlyDebt").value(3000));
    }

    @Test
    void withoutFiguresAnywhereScoringIsABadRequest() throws Exception {
        String loan = createLoan("5000");
        postEmpty(loan + "/documents");

        postEmpty(loan + "/score").andExpect(status().isBadRequest());
        getAsStaff(loan).andExpect(jsonPath("$.status").value("DOCUMENTS_CHECKED"));
    }
}
