package com.loanworkflow.loan;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;

@WebMvcTest(LoanController.class)
@Import({InMemoryLoanRepository.class, ApiExceptionHandler.class})
class LoanDetailsTest extends LoanApiTestBase {

    private String createFor(String applicant, String amount) throws Exception {
        return postJson("/loans", "{\"applicant\":\"" + applicant + "\",\"amount\":" + amount + "}")
                .andReturn().getResponse().getHeader("Location");
    }

    @Test
    void aNewLoanHasEmptyScoreAndApprovals() throws Exception {
        mvc.perform(get(createFor("eva", "5000")))
                .andExpect(jsonPath("$.applicant").value("eva"))
                .andExpect(jsonPath("$.status").value("SUBMITTED"))
                .andExpect(jsonPath("$.createdAt").isNotEmpty())
                .andExpect(jsonPath("$.score").doesNotExist())
                .andExpect(jsonPath("$.risk").doesNotExist())
                .andExpect(jsonPath("$.approvedBy.length()").value(0))
                .andExpect(jsonPath("$.requiredApprovals").value(1));
    }

    @Test
    void aScoredLoanShowsItsScoreAndRisk() throws Exception {
        String loan = createFor("eva", "5000");
        postEmpty(loan + "/documents");
        postJson(loan + "/score", GOOD_PROFILE);

        mvc.perform(get(loan))
                .andExpect(jsonPath("$.status").value("SCORED"))
                .andExpect(jsonPath("$.score").value(700))
                .andExpect(jsonPath("$.risk").value("LOW"));
    }

    @Test
    void aLoanAbove10000NeedsTwoApprovalsAndShowsTheFirst() throws Exception {
        String loan = createFor("eva", "25000");
        postEmpty(loan + "/documents");
        postJson(loan + "/score", GOOD_PROFILE);
        postJson(loan + "/approve", "{\"approver\":\"carol\"}");

        mvc.perform(get(loan))
                .andExpect(jsonPath("$.status").value("SCORED"))
                .andExpect(jsonPath("$.requiredApprovals").value(2))
                .andExpect(jsonPath("$.approvedBy.length()").value(1))
                .andExpect(jsonPath("$.approvedBy[0]").value("carol"));
    }

    @Test
    void aRejectedLoanKeepsItsScore() throws Exception {
        String loan = createFor("eva", "5000");
        postEmpty(loan + "/documents");
        postJson(loan + "/score", BAD_PROFILE);

        mvc.perform(get(loan))
                .andExpect(jsonPath("$.status").value("REJECTED"))
                .andExpect(jsonPath("$.risk").value("HIGH"))
                .andExpect(jsonPath("$.score").isNumber());
    }

    @Test
    void aNewLoanHasNoHistory() throws Exception {
        mvc.perform(get(createFor("eva", "5000") + "/history"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void historyListsEachStepOldestFirst() throws Exception {
        String loan = createFor("eva", "5000");
        postEmpty(loan + "/documents");
        postJson(loan + "/score", GOOD_PROFILE);

        mvc.perform(get(loan + "/history"))
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].from").value("SUBMITTED"))
                .andExpect(jsonPath("$[0].to").value("DOCUMENTS_CHECKED"))
                .andExpect(jsonPath("$[1].from").value("DOCUMENTS_CHECKED"))
                .andExpect(jsonPath("$[1].to").value("SCORED"))
                .andExpect(jsonPath("$[0].at").isNotEmpty());
    }

    @Test
    void aFirstApprovalThatIsNotEnoughIsNotInTheHistory() throws Exception {
        String loan = createFor("eva", "25000");
        postEmpty(loan + "/documents");
        postJson(loan + "/score", GOOD_PROFILE);
        postJson(loan + "/approve", "{\"approver\":\"carol\"}");

        mvc.perform(get(loan + "/history"))
                .andExpect(jsonPath("$.length()").value(2));
    }

    @Test
    void aHighRiskScoreGivesTwoEntries() throws Exception {
        String loan = createFor("eva", "5000");
        postEmpty(loan + "/documents");
        postJson(loan + "/score", BAD_PROFILE);

        mvc.perform(get(loan + "/history"))
                .andExpect(jsonPath("$.length()").value(3))
                .andExpect(jsonPath("$[1].to").value("SCORED"))
                .andExpect(jsonPath("$[2].from").value("SCORED"))
                .andExpect(jsonPath("$[2].to").value("REJECTED"));
    }

    @Test
    void historyOfAnUnknownLoanIsNotFound() throws Exception {
        mvc.perform(get("/loans/does-not-exist/history")).andExpect(status().isNotFound());
    }
}
