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
class LoanApprovalTest extends LoanApiTestBase {

    private String scoredLoan(String amount) throws Exception {
        String loan = createLoan(amount);
        postEmpty(loan + "/documents");
        postJson(loan + "/score", GOOD_PROFILE);
        return loan;
    }

    private static String approver(String name) {
        return "{\"approver\":\"" + name + "\"}";
    }

    @Test
    void smallLoanIsApprovedByOneApprover() throws Exception {
        postJson(scoredLoan("5000") + "/approve", approver("anna"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APPROVED"));
    }

    @Test
    void largeLoanWaitsForASecondApprover() throws Exception {
        String loan = scoredLoan("50000");

        postJson(loan + "/approve", approver("anna"))
                .andExpect(jsonPath("$.status").value("SCORED"));
        postJson(loan + "/approve", approver("ben"))
                .andExpect(jsonPath("$.status").value("APPROVED"));
    }

    @Test
    void sameApproverCannotApproveTwice() throws Exception {
        String loan = scoredLoan("50000");
        postJson(loan + "/approve", approver("anna"));

        postJson(loan + "/approve", approver("anna")).andExpect(status().isConflict());
    }

    @Test
    void anApproverCannotApproveTheirOwnLoan() throws Exception {
        // "dan" applies for this loan, and then tries to approve it as an approver
        String loan = createLoanAs("dan", "5000");
        postEmpty(loan + "/documents");
        postJson(loan + "/score", GOOD_PROFILE);

        postJson(loan + "/approve", approver("dan")).andExpect(status().isConflict());
    }

    @Test
    void cannotApproveBeforeScoring() throws Exception {
        postJson(createLoan("5000") + "/approve", approver("anna")).andExpect(status().isConflict());
    }

    @Test
    void approvedLoanCanBeDisbursed() throws Exception {
        String loan = scoredLoan("5000");
        postJson(loan + "/approve", approver("anna"));

        postJson(loan + "/disburse", TERMS)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REPAYING"));
        getAsStaff(loan).andExpect(jsonPath("$.status").value("REPAYING"));
    }

    @Test
    void cannotDisburseBeforeApproval() throws Exception {
        postJson(scoredLoan("5000") + "/disburse", TERMS).andExpect(status().isConflict());
    }
}
