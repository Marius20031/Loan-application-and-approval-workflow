package com.loanworkflow.loan;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.loanworkflow.security.SecurityConfig;

/**
 * Shared helpers for the loan API tests. Every request is made by a signed-in user, because the
 * API refuses anonymous requests. The role is chosen from the path, like in the real application.
 */
abstract class LoanApiTestBase {

    static final String GOOD_PROFILE =
            "{\"monthlyIncome\":5000,\"monthlyDebt\":500,\"yearsEmployed\":5,\"missedPayments\":0}";
    static final String BAD_PROFILE =
            "{\"monthlyIncome\":5000,\"monthlyDebt\":3000,\"yearsEmployed\":1,\"missedPayments\":2}";

    static final String TERMS = "{\"method\":\"annuity\",\"rate\":10,\"months\":12}";

    /** The customer who applies in these tests. */
    static final String APPLICANT = "carol";

    @Autowired
    protected MockMvc mvc;

    /** Who applies for the next POST /loans. Tests change it to have loans of different people. */
    protected String nextApplicant = APPLICANT;

    /** Creates a loan as this applicant and returns its path. */
    protected String createLoanAs(String applicant, String amount) throws Exception {
        String before = nextApplicant;
        nextApplicant = applicant;
        try {
            return createLoan(amount);
        } finally {
            nextApplicant = before;
        }
    }

    /** Signs the request in as the right person for the endpoint it calls. */
    protected MockHttpServletRequestBuilder asRoleFor(MockHttpServletRequestBuilder request, String path,
                                                      String approver) {
        if (path.equals("/loans")) {
            return request.with(user(nextApplicant).roles("APPLICANT"));
        }
        if (path.endsWith("/documents") || path.endsWith("/score")) {
            return request.with(user("olga").roles("OFFICER"));
        }
        if (path.endsWith("/approve") || path.endsWith("/reject")) {
            return request.with(user(approver).roles("APPROVER"));
        }
        if (path.endsWith("/disburse")) {
            return request.with(user("olga").roles("OFFICER"));
        }
        // reading: a member of staff
        return request.with(user("olga").roles("OFFICER"));
    }

    protected ResultActions postJson(String path, String json) throws Exception {
        return mvc.perform(asRoleFor(post(path), path, approverFrom(json))
                .contentType(MediaType.APPLICATION_JSON).content(json));
    }

    /** A path like /loans/abc/documents: every document of the loan is accepted first, as an officer would. */
    protected ResultActions postEmpty(String path) throws Exception {
        if (path.endsWith("/documents") && !path.contains("does-not-exist")) {
            com.loanworkflow.document.DocumentsFixture.acceptAll(mvc, path.substring(0, path.length() - "/documents".length()));
        }
        return rawPostEmpty(path);
    }

    /** Posts without preparing anything. */
    protected ResultActions rawPostEmpty(String path) throws Exception {
        return mvc.perform(asRoleFor(post(path), path, "dan"));
    }

    /** Reads as a member of staff. */
    protected ResultActions getAsStaff(String path) throws Exception {
        return mvc.perform(get(path).with(user("olga").roles("OFFICER")));
    }

    /** Takes the approver from {"approver":"x"}, kept so the tests read like before; "dan" otherwise. */
    private static String approverFrom(String json) {
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("\"approver\":\"([^\"]+)\"").matcher(json);
        return m.find() ? m.group(1) : "dan";
    }

    /** Creates a loan for the applicant and returns its path, for example /loans/1234. */
    protected String createLoan(String amount) throws Exception {
        return postJson("/loans", "{\"amount\":" + amount + "}")
                .andReturn().getResponse().getHeader("Location");
    }
}
