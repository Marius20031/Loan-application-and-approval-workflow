package com.loanworkflow.loan;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;

import com.loanworkflow.document.DocumentController;
import com.loanworkflow.document.DocumentTestConfig;
import com.loanworkflow.security.SecurityConfig;

@WebMvcTest({LoanController.class, DocumentController.class})
@Import({InMemoryLoanRepository.class, ApiExceptionHandler.class, SecurityConfig.class, DocumentTestConfig.class})
class LoanDocumentsTest extends LoanApiTestBase {

    @Test
    void documentCheckMovesTheLoanForward() throws Exception {
        String loan = createLoan("5000");

        postEmpty(loan + "/documents")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DOCUMENTS_CHECKED"));
    }

    @Test
    void theNewStatusIsKept() throws Exception {
        String loan = createLoan("5000");
        postEmpty(loan + "/documents");

        getAsStaff(loan).andExpect(jsonPath("$.status").value("DOCUMENTS_CHECKED"));
    }

    @Test
    void unknownLoanIsNotFound() throws Exception {
        postEmpty("/loans/does-not-exist/documents").andExpect(status().isNotFound());
    }

    @Test
    void checkingTwiceIsAConflict() throws Exception {
        String loan = createLoan("5000");
        postEmpty(loan + "/documents");

        rawPostEmpty(loan + "/documents")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").exists());
    }
}
