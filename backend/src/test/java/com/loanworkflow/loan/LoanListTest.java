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
class LoanListTest extends LoanApiTestBase {

    private String create(String applicant, String amount) throws Exception {
        return createLoanAs(applicant, amount);
    }

    @Test
    void anEmptyListIsAnEmptyArray() throws Exception {
        getAsStaff("/loans?applicant=nobody")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void filterByApplicantOnlyReturnsThatApplicant() throws Exception {
        create("zoe", "1000");
        create("zoe", "2000");
        create("yan", "3000");

        getAsStaff("/loans?applicant=zoe")
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].applicant").value("zoe"))
                .andExpect(jsonPath("$[1].applicant").value("zoe"));
    }

    @Test
    void filterByStatus() throws Exception {
        String loan = create("kim", "1500");
        postEmpty(loan + "/documents");

        getAsStaff("/loans?applicant=kim&status=DOCUMENTS_CHECKED")
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].status").value("DOCUMENTS_CHECKED"));
        getAsStaff("/loans?applicant=kim&status=SUBMITTED")
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void newestLoanComesFirst() throws Exception {
        create("lea", "1000");
        Thread.sleep(5);
        create("lea", "2000");

        getAsStaff("/loans?applicant=lea")
                .andExpect(jsonPath("$[0].amount").value(2000))
                .andExpect(jsonPath("$[1].amount").value(1000));
    }

    @Test
    void unknownStatusIsABadRequest() throws Exception {
        getAsStaff("/loans?status=NOPE")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").exists());
    }

    @Test
    void everyLoanInTheListHasAnId() throws Exception {
        create("ned", "1000");

        getAsStaff("/loans?applicant=ned")
                .andExpect(jsonPath("$[0].id").isNotEmpty());
    }
}
