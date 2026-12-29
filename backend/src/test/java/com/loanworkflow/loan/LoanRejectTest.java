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
class LoanRejectTest extends LoanApiTestBase {

    private static String reason(String text) {
        return "{\"reason\":\"" + text + "\"}";
    }

    private String scoredLoan(String amount) throws Exception {
        String loan = createLoan(amount);
        postEmpty(loan + "/documents");
        postJson(loan + "/score", GOOD_PROFILE);
        return loan;
    }

    @Test
    void anApproverCanRejectAScoredLoanWithAReason() throws Exception {
        String loan = scoredLoan("5000");

        postJson(loan + "/reject", reason("Income is too low for this amount"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REJECTED"))
                .andExpect(jsonPath("$.rejectionReason").value("Income is too low for this amount"));
    }

    @Test
    void theReasonIsKeptAndShownWithTheLoan() throws Exception {
        String loan = scoredLoan("5000");
        postJson(loan + "/reject", reason("Missing proof of income"));

        getAsStaff(loan)
                .andExpect(jsonPath("$.status").value("REJECTED"))
                .andExpect(jsonPath("$.rejectionReason").value("Missing proof of income"));
    }

    @Test
    void aLoanThatIsNotRejectedHasNoReason() throws Exception {
        getAsStaff(scoredLoan("5000"))
                .andExpect(jsonPath("$.rejectionReason").doesNotExist());
    }

    @Test
    void aReasonIsRequired() throws Exception {
        String loan = scoredLoan("5000");

        postJson(loan + "/reject", "{}").andExpect(status().isBadRequest());
        postJson(loan + "/reject", reason("   ")).andExpect(status().isBadRequest());
        getAsStaff(loan).andExpect(jsonPath("$.status").value("SCORED"));
    }

    @Test
    void aLoanCanBeRejectedBeforeItIsScored() throws Exception {
        String loan = createLoan("5000");

        postJson(loan + "/reject", reason("Not a resident"))
                .andExpect(jsonPath("$.status").value("REJECTED"));
    }

    @Test
    void theHistoryShowsTheRejection() throws Exception {
        String loan = scoredLoan("5000");
        postJson(loan + "/reject", reason("Too risky"));

        getAsStaff(loan + "/history")
                .andExpect(jsonPath("$[2].from").value("SCORED"))
                .andExpect(jsonPath("$[2].to").value("REJECTED"));
    }

    @Test
    void aLoanWithOneApprovalOfTwoCanStillBeRejected() throws Exception {
        String loan = scoredLoan("25000");
        postJson(loan + "/approve", "{\"approver\":\"dan\"}")
                .andExpect(jsonPath("$.status").value("SCORED"));

        postJson(loan + "/reject", reason("The second approver disagrees"))
                .andExpect(jsonPath("$.status").value("REJECTED"));
    }

    @Test
    void anApprovedLoanCannotBeRejected() throws Exception {
        String loan = scoredLoan("5000");
        postJson(loan + "/approve", "{\"approver\":\"dan\"}")
                .andExpect(jsonPath("$.status").value("APPROVED"));

        postJson(loan + "/reject", reason("Changed my mind")).andExpect(status().isConflict());
        getAsStaff(loan).andExpect(jsonPath("$.status").value("APPROVED"));
    }

    @Test
    void aRejectedLoanCannotBeRejectedAgainOrApproved() throws Exception {
        String loan = scoredLoan("5000");
        postJson(loan + "/reject", reason("No"));

        postJson(loan + "/reject", reason("Again")).andExpect(status().isConflict());
        postJson(loan + "/approve", "{\"approver\":\"dan\"}").andExpect(status().isConflict());
    }

    @Test
    void anUnknownLoanIsNotFound() throws Exception {
        postJson("/loans/does-not-exist/reject", reason("No")).andExpect(status().isNotFound());
    }
}
