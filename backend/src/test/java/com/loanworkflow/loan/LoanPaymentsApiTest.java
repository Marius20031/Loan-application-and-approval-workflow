package com.loanworkflow.loan;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;

import com.loanworkflow.document.DocumentController;
import com.loanworkflow.document.DocumentTestConfig;
import com.loanworkflow.security.SecurityConfig;

@WebMvcTest({LoanController.class, DocumentController.class})
@Import({InMemoryLoanRepository.class, ApiExceptionHandler.class, SecurityConfig.class, DocumentTestConfig.class})
class LoanPaymentsApiTest extends LoanApiTestBase {

    private String paidOutLoan() throws Exception {
        String loan = createLoan("12000");
        postEmpty(loan + "/documents");
        postJson(loan + "/score", GOOD_PROFILE);
        postJson(loan + "/approve", "{\"approver\":\"anna\"}");
        postJson(loan + "/approve", "{\"approver\":\"ben\"}");
        postJson(loan + "/disburse", TERMS).andExpect(status().isOk());
        return loan;
    }

    private org.springframework.test.web.servlet.ResultActions payAs(String name, String loan, String body)
            throws Exception {
        return mvc.perform(post(loan + "/payments").with(user(name).roles("APPLICANT"))
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }

    @Test
    void disburseSavesTheTermsAndTheLoanShowsThem() throws Exception {
        String loan = paidOutLoan();

        getAsStaff(loan)
                .andExpect(jsonPath("$.status").value("REPAYING"))
                .andExpect(jsonPath("$.terms.method").value("annuity"))
                .andExpect(jsonPath("$.terms.rate").value(10))
                .andExpect(jsonPath("$.terms.months").value(12))
                .andExpect(jsonPath("$.overduePayments").value(0));
    }

    @Test
    void aLoanThatIsNotPaidOutHasNoTermsAndNoPayments() throws Exception {
        String loan = createLoan("5000");

        getAsStaff(loan).andExpect(jsonPath("$.terms").doesNotExist()).andExpect(jsonPath("$.overduePayments").value(0));
        getAsStaff(loan + "/payments").andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "{}",
            "{\"method\":\"magic\",\"rate\":10,\"months\":12}",
            "{\"method\":\"annuity\",\"months\":12}",
            "{\"method\":\"annuity\",\"rate\":-1,\"months\":12}",
            "{\"method\":\"annuity\",\"rate\":101,\"months\":12}",
            "{\"method\":\"annuity\",\"rate\":10}",
            "{\"method\":\"annuity\",\"rate\":10,\"months\":0}",
            "{\"method\":\"annuity\",\"rate\":10,\"months\":361}",
            "{\"method\":\"annuity\",\"rate\":10,\"months\":1.5}"})
    void wrongTermsAreRefusedAndTheLoanIsNotPaidOut(String terms) throws Exception {
        String loan = createLoan("5000");
        postEmpty(loan + "/documents");
        postJson(loan + "/score", GOOD_PROFILE);
        postJson(loan + "/approve", "{\"approver\":\"anna\"}");

        postJson(loan + "/disburse", terms).andExpect(status().isBadRequest());

        getAsStaff(loan).andExpect(jsonPath("$.status").value("APPROVED"));
    }

    @Test
    void thePaymentsAreListedInOrder() throws Exception {
        String loan = paidOutLoan();

        getAsStaff(loan + "/payments")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(12))
                .andExpect(jsonPath("$[0].number").value(1))
                .andExpect(jsonPath("$[0].payment").value(1054.99))
                .andExpect(jsonPath("$[0].status").value("OPEN"))
                .andExpect(jsonPath("$[0].dueDate").exists())
                .andExpect(jsonPath("$[0].paidAt").doesNotExist())
                .andExpect(jsonPath("$[11].remainingBalance").value(0));
    }

    @Test
    void theCustomerPaysInOrder() throws Exception {
        String loan = paidOutLoan();

        payAs("carol", loan, "{\"number\":1}").andExpect(status().isOk()).andExpect(jsonPath("$.status").value("REPAYING"));

        getAsStaff(loan + "/payments")
                .andExpect(jsonPath("$[0].status").value("PAID"))
                .andExpect(jsonPath("$[0].paidAt").exists())
                .andExpect(jsonPath("$[1].status").value("OPEN"));
    }

    @Test
    void payingTheSameNumberTwiceOrSkippingAMonthIs409() throws Exception {
        String loan = paidOutLoan();

        payAs("carol", loan, "{\"number\":2}").andExpect(status().isConflict());
        payAs("carol", loan, "{\"number\":1}").andExpect(status().isOk());
        payAs("carol", loan, "{\"number\":1}").andExpect(status().isConflict());
    }

    @ParameterizedTest
    @ValueSource(strings = {"{}", "{\"number\":1.5}", "{\"number\":\"x\"}", "{\"number\":0}", "{\"number\":13}"})
    void aMissingOrWrongNumberIs400(String body) throws Exception {
        payAs("carol", paidOutLoan(), body).andExpect(status().isBadRequest());
    }

    @Test
    void theLastPaymentClosesTheLoan() throws Exception {
        String loan = createLoan("1200");
        postEmpty(loan + "/documents");
        postJson(loan + "/score", GOOD_PROFILE);
        postJson(loan + "/approve", "{\"approver\":\"anna\"}");
        postJson(loan + "/disburse", "{\"method\":\"fixed-principal\",\"rate\":5,\"months\":2}");

        payAs("carol", loan, "{\"number\":1}");
        payAs("carol", loan, "{\"number\":2}").andExpect(jsonPath("$.status").value("CLOSED"));

        getAsStaff(loan + "/history").andExpect(jsonPath("$[?(@.to=='CLOSED')]").exists());
        payAs("carol", loan, "{\"number\":2}").andExpect(status().isConflict());
    }

    @Test
    void aLoanThatIsNotPaidOutCannotBePaid() throws Exception {
        payAs("carol", createLoan("5000"), "{\"number\":1}").andExpect(status().isConflict());
    }

    @Test
    void staffCannotPay() throws Exception {
        String loan = paidOutLoan();

        mvc.perform(post(loan + "/payments").with(user("olga").roles("OFFICER"))
                .contentType(MediaType.APPLICATION_JSON).content("{\"number\":1}")).andExpect(status().isForbidden());
        mvc.perform(post(loan + "/payments").with(user("dan").roles("APPROVER"))
                .contentType(MediaType.APPLICATION_JSON).content("{\"number\":1}")).andExpect(status().isForbidden());
    }

    @Test
    void anotherCustomerGets404ForTheLoanAndItsPayments() throws Exception {
        String loan = paidOutLoan();

        payAs("mallory", loan, "{\"number\":1}").andExpect(status().isNotFound());
        mvc.perform(get(loan + "/payments").with(user("mallory").roles("APPLICANT"))).andExpect(status().isNotFound());
        mvc.perform(get(loan + "/payments").with(user("carol").roles("APPLICANT"))).andExpect(status().isOk());
    }

    @Test
    void unknownLoanIs404() throws Exception {
        getAsStaff("/loans/does-not-exist/payments").andExpect(status().isNotFound());
        payAs("carol", "/loans/does-not-exist", "{\"number\":1}").andExpect(status().isNotFound());
    }
}
