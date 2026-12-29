package com.loanworkflow.security;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import com.loanworkflow.loan.ApiExceptionHandler;
import com.loanworkflow.loan.InMemoryLoanRepository;
import com.loanworkflow.document.DocumentController;
import com.loanworkflow.document.DocumentTestConfig;
import com.loanworkflow.loan.LoanController;

/** The role table of docs/api-contract.md, one case per cell, plus the rules about whose loan it is. */
@WebMvcTest({LoanController.class, DocumentController.class})
@Import({InMemoryLoanRepository.class, ApiExceptionHandler.class, SecurityConfig.class, DocumentTestConfig.class})
class SecurityRulesTest {

    private static final String PROFILE =
            "{\"monthlyIncome\":5000,\"monthlyDebt\":500,\"yearsEmployed\":5,\"missedPayments\":0}";

    @Autowired
    private MockMvc mvc;

    private static RequestPostProcessor applicant(String name) {
        return user(name).roles("APPLICANT");
    }

    private static RequestPostProcessor officer() {
        return user("olga").roles("OFFICER");
    }

    private static RequestPostProcessor approver(String name) {
        return user(name).roles("APPROVER");
    }

    private String newLoanBy(String applicantName, String amount) throws Exception {
        return mvc.perform(post("/loans").with(applicant(applicantName))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"amount\":" + amount + "}"))
                .andReturn().getResponse().getHeader("Location");
    }

    private String scoredLoan(String applicantName, String amount) throws Exception {
        String loan = newLoanBy(applicantName, amount);
        com.loanworkflow.document.DocumentsFixture.acceptAll(mvc, loan);
        mvc.perform(post(loan + "/documents").with(officer()));
        mvc.perform(post(loan + "/score").with(officer()).contentType(MediaType.APPLICATION_JSON).content(PROFILE));
        return loan;
    }

    // ---- 401: nobody is signed in ----

    @ParameterizedTest
    @CsvSource({
            "POST, /loans", "GET, /loans", "GET, /loans/abc", "GET, /loans/abc/history",
            "GET, /loans/abc/schedule", "POST, /loans/abc/documents", "POST, /loans/abc/score",
            "POST, /loans/abc/approve", "POST, /loans/abc/reject", "POST, /loans/abc/disburse",
            "GET, /loans/abc/payments", "POST, /loans/abc/payments", "GET, /loans/abc/files",
            "POST, /loans/abc/files", "GET, /loans/abc/files/f1", "POST, /loans/abc/files/f1/accept",
            "POST, /loans/abc/files/f1/reject",
            "GET, /me", "POST, /logout"})
    void everyEndpointExceptLoginNeedsASession(String method, String path) throws Exception {
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request(
                        org.springframework.http.HttpMethod.valueOf(method), path)
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error").exists());
    }

    // ---- 403: signed in, but the role does not allow it ----

    @Test
    void anOfficerCannotApplyForALoan() throws Exception {
        mvc.perform(post("/loans").with(officer()).contentType(MediaType.APPLICATION_JSON).content("{\"amount\":100}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void anApproverCannotApplyForALoan() throws Exception {
        mvc.perform(post("/loans").with(approver("dan")).contentType(MediaType.APPLICATION_JSON).content("{\"amount\":100}"))
                .andExpect(status().isForbidden());
    }

    @ParameterizedTest
    @CsvSource({"/documents", "/score", "/approve", "/reject", "/disburse"})
    void anApplicantCannotDoAnyStaffStep(String step) throws Exception {
        String loan = newLoanBy("amy", "1000");

        mvc.perform(post(loan + step).with(applicant("amy")).contentType(MediaType.APPLICATION_JSON).content(PROFILE))
                .andExpect(status().isForbidden());
    }

    @ParameterizedTest
    @CsvSource({"/documents", "/score"})
    void anApproverCannotCheckDocumentsOrScore(String step) throws Exception {
        String loan = newLoanBy("amy", "1000");

        mvc.perform(post(loan + step).with(approver("dan")).contentType(MediaType.APPLICATION_JSON).content(PROFILE))
                .andExpect(status().isForbidden());
    }

    @ParameterizedTest
    @CsvSource({"/approve", "/reject"})
    void anOfficerCannotApproveOrReject(String step) throws Exception {
        String loan = scoredLoan("amy", "1000");

        mvc.perform(post(loan + step).with(officer()).contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"x\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void bothOfficersAndApproversMayPayOut() throws Exception {
        String loan = scoredLoan("amy", "1000");
        mvc.perform(post(loan + "/approve").with(approver("dan")));

        mvc.perform(post(loan + "/disburse").with(approver("dan")).contentType(MediaType.APPLICATION_JSON)
                .content("{\"method\":\"annuity\",\"rate\":10,\"months\":12}")).andExpect(status().isOk());
    }

    @Test
    void the403AnswerIsJson() throws Exception {
        mvc.perform(post("/loans").with(officer()).contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error").exists());
    }

    // ---- who is who comes from the session ----

    @Test
    void anApproverInTheBodyIsIgnored() throws Exception {
        String loan = scoredLoan("amy", "1000");

        // the session says "dan"; the body claims "mallory"
        mvc.perform(post(loan + "/approve").with(approver("dan"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"approver\":\"mallory\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.approvedBy[0]").value("dan"));
    }

    @Test
    void anApplicantInTheBodyIsIgnored() throws Exception {
        mvc.perform(post("/loans").with(applicant("amy")).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"applicant\":\"mallory\",\"amount\":1000}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.applicant").value("amy"));
    }

    @Test
    void theRejectedByNameComesFromTheSession() throws Exception {
        String loan = scoredLoan("amy", "1000");

        mvc.perform(post(loan + "/reject").with(approver("dan")).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"Too risky\",\"rejectedBy\":\"mallory\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.rejectedBy").value("dan"))
                .andExpect(jsonPath("$.rejectionReason").value("Too risky"));
    }

    // ---- 404: an applicant only sees their own loans ----

    @Test
    void anApplicantGetsNotFoundForSomebodyElsesLoan() throws Exception {
        String loan = newLoanBy("amy", "1000");

        mvc.perform(get(loan).with(applicant("ben"))).andExpect(status().isNotFound());
        mvc.perform(get(loan + "/history").with(applicant("ben"))).andExpect(status().isNotFound());
        mvc.perform(get(loan + "/schedule?rate=10&months=3").with(applicant("ben"))).andExpect(status().isNotFound());
    }

    @Test
    void anApplicantSeesTheirOwnLoan() throws Exception {
        String loan = newLoanBy("amy", "1000");

        mvc.perform(get(loan).with(applicant("amy")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.applicant").value("amy"));
    }

    @Test
    void anApplicantsListOnlyHoldsTheirOwnLoansWhateverTheParameters() throws Exception {
        // names used by this test only, because all the tests share one in-memory store
        newLoanBy("list-owner", "1000");
        newLoanBy("list-other", "2000");

        mvc.perform(get("/loans").with(applicant("list-owner")))
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].applicant").value("list-owner"));
        // asking for somebody else's loans changes nothing
        mvc.perform(get("/loans?applicant=list-other").with(applicant("list-owner")))
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].applicant").value("list-owner"));
    }

    @Test
    void staffSeeEveryonesLoans() throws Exception {
        newLoanBy("cat", "1000");
        newLoanBy("dot", "2000");

        mvc.perform(get("/loans?applicant=cat").with(officer())).andExpect(jsonPath("$.length()").value(1));
        mvc.perform(get("/loans").with(approver("dan"))).andExpect(status().isOk());
    }

    @Test
    void anUnknownLoanIsNotFoundForStaff() throws Exception {
        mvc.perform(get("/loans/does-not-exist").with(officer())).andExpect(status().isNotFound());
    }

    @Test
    void anythingNotInTheTableIsRefused() throws Exception {
        mvc.perform(get("/secret").with(approver("dan"))).andExpect(status().isForbidden());
    }

    @Test
    void anApproverCannotApproveTheirOwnApplication() throws Exception {
        String loan = scoredLoan("dan", "1000");

        mvc.perform(post(loan + "/approve").with(approver("dan"))).andExpect(status().isConflict());
    }
}
