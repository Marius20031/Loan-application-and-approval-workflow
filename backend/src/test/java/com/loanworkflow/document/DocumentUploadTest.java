package com.loanworkflow.document;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import com.jayway.jsonpath.JsonPath;
import com.loanworkflow.loan.ApiExceptionHandler;
import com.loanworkflow.loan.InMemoryLoanRepository;
import com.loanworkflow.loan.LoanController;
import com.loanworkflow.security.SecurityConfig;

@WebMvcTest({LoanController.class, DocumentController.class})
@Import({InMemoryLoanRepository.class, ApiExceptionHandler.class, SecurityConfig.class, DocumentTestConfig.class})
class DocumentUploadTest extends AbstractMvcTest {

    static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 1, 2};
    static final byte[] JPG = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 1, 2};

    private static RequestPostProcessor customer() {
        return user("carol").roles("APPLICANT");
    }

    private static RequestPostProcessor officer() {
        return user("olga").roles("OFFICER");
    }

    private String newLoan(String type, String amount) throws Exception {
        return mvc.perform(post("/loans").with(customer()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"amount\":" + amount + ",\"loanType\":\"" + type + "\"}"))
                .andReturn().getResponse().getHeader("Location");
    }

    private ResultActions upload(String loan, String type, String name, byte[] bytes) throws Exception {
        return mvc.perform(multipart(loan + "/files").file(new MockMultipartFile("file", name, "application/pdf", bytes))
                .param("type", type).with(customer()));
    }

    private String fileId(ResultActions result, String type) throws Exception {
        java.util.List<String> ids = JsonPath.read(result.andReturn().getResponse().getContentAsString(),
                "$[?(@.type=='" + type + "')].file.id");
        return ids.get(0);
    }

    private ResultActions accept(String loan, String id, String body) throws Exception {
        return mvc.perform(post(loan + "/files/" + id + "/accept").with(officer())
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }

    @ParameterizedTest
    @CsvSource({"PERSONAL, 2", "AUTO, 3", "MORTGAGE, 4", "BUSINESS, 3"})
    void eachLoanTypeNeedsItsDocuments(String type, int count) throws Exception {
        mvc.perform(get(newLoan(type, "1000") + "/files").with(officer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(count))
                .andExpect(jsonPath("$[0].file").doesNotExist());
    }

    @Test
    void aBigPersonalLoanAlsoNeedsACollateral() throws Exception {
        mvc.perform(get(newLoan("PERSONAL", "60000") + "/files").with(officer()))
                .andExpect(jsonPath("$.length()").value(3));
    }

    @Test
    void uploadingAddsAPendingFile() throws Exception {
        String loan = newLoan("PERSONAL", "1000");

        upload(loan, "IDENTITY_CARD", "id-card.pdf", DocumentsFixture.PDF)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.type=='IDENTITY_CARD')].file.name").value("id-card.pdf"))
                .andExpect(jsonPath("$[?(@.type=='IDENTITY_CARD')].file.status").value("PENDING"));
    }

    @Test
    void pngAndJpgAreAllowedToo() throws Exception {
        String loan = newLoan("PERSONAL", "1000");

        upload(loan, "IDENTITY_CARD", "a.png", PNG).andExpect(status().isOk());
        upload(loan, "PROOF_OF_INCOME", "b.jpg", JPG).andExpect(status().isOk());
    }

    @Test
    void theFirstBytesDecideNotTheName() throws Exception {
        String loan = newLoan("PERSONAL", "1000");

        upload(loan, "IDENTITY_CARD", "id.pdf", "<html><script>alert(1)</script>".getBytes())
                .andExpect(status().isBadRequest());
        upload(loan, "IDENTITY_CARD", "id.pdf", new byte[0]).andExpect(status().isBadRequest());
        upload(loan, "IDENTITY_CARD", "id.pdf", new byte[5 * 1024 * 1024 + 1]).andExpect(status().isBadRequest());
    }

    @Test
    void aDocumentTheLoanDoesNotNeedIsRefused() throws Exception {
        upload(newLoan("PERSONAL", "1000"), "PROPERTY_DEED", "d.pdf", DocumentsFixture.PDF)
                .andExpect(status().isBadRequest());
    }

    @Test
    void aNewFileReplacesTheOldOneWithANewId() throws Exception {
        String loan = newLoan("PERSONAL", "1000");
        String first = fileId(upload(loan, "IDENTITY_CARD", "a.pdf", DocumentsFixture.PDF), "IDENTITY_CARD");

        ResultActions second = upload(loan, "IDENTITY_CARD", "b.pdf", DocumentsFixture.PDF);
        String secondId = fileId(second, "IDENTITY_CARD");

        org.junit.jupiter.api.Assertions.assertNotEquals(first, secondId);
        mvc.perform(get(loan + "/files/" + first).with(officer())).andExpect(status().isNotFound());
        accept(loan, first, "{\"expiryDate\":\"2099-01-01\"}").andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("This file was replaced or does not exist."));
    }

    @Test
    void anAcceptedFileCannotBeReplaced() throws Exception {
        String loan = newLoan("PERSONAL", "1000");
        String id = fileId(upload(loan, "PROOF_OF_INCOME", "a.pdf", DocumentsFixture.PDF), "PROOF_OF_INCOME");
        accept(loan, id, "{}").andExpect(status().isOk());

        upload(loan, "PROOF_OF_INCOME", "b.pdf", DocumentsFixture.PDF).andExpect(status().isConflict());
    }

    @Test
    void theFileIsOpenedWithTheTypeOfItsBytesNotOfItsName() throws Exception {
        String loan = newLoan("PERSONAL", "1000");
        String id = fileId(upload(loan, "IDENTITY_CARD", "scan.pdf", PNG), "IDENTITY_CARD");

        byte[] body = mvc.perform(get(loan + "/files/" + id).with(officer()))
                .andExpect(status().isOk())
                .andExpect(content().contentType("image/png"))
                .andExpect(header().string("Content-Disposition", org.hamcrest.Matchers.startsWith("inline")))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andReturn().getResponse().getContentAsByteArray();

        assertArrayEquals(PNG, body);
    }

    @Test
    void aFileNameWithAPathIsCutToItsLastPart() throws Exception {
        String loan = newLoan("PERSONAL", "1000");

        upload(loan, "IDENTITY_CARD", "..\\..\\evil/../id.pdf", DocumentsFixture.PDF)
                .andExpect(jsonPath("$[?(@.type=='IDENTITY_CARD')].file.name").value("id.pdf"));
    }

    @Test
    void accepting() throws Exception {
        String loan = newLoan("PERSONAL", "1000");
        String id = fileId(upload(loan, "IDENTITY_CARD", "a.pdf", DocumentsFixture.PDF), "IDENTITY_CARD");

        accept(loan, id, "{\"expiryDate\":\"2099-01-01\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.type=='IDENTITY_CARD')].file.status").value("VERIFIED"))
                .andExpect(jsonPath("$[?(@.type=='IDENTITY_CARD')].file.expiryDate").value("2099-01-01"));
        accept(loan, id, "{\"expiryDate\":\"2099-01-01\"}").andExpect(status().isConflict());
    }

    @Test
    void anIdentityCardNeedsADateThatIsNotInThePast() throws Exception {
        String loan = newLoan("PERSONAL", "1000");
        String id = fileId(upload(loan, "IDENTITY_CARD", "a.pdf", DocumentsFixture.PDF), "IDENTITY_CARD");

        accept(loan, id, "{}").andExpect(status().isBadRequest());
        accept(loan, id, "{\"expiryDate\":\"2001-01-01\"}").andExpect(status().isBadRequest());
    }

    @Test
    void rejectingNeedsAReasonAndTheCustomerReadsIt() throws Exception {
        String loan = newLoan("PERSONAL", "1000");
        String id = fileId(upload(loan, "PROOF_OF_INCOME", "a.pdf", DocumentsFixture.PDF), "PROOF_OF_INCOME");

        mvc.perform(post(loan + "/files/" + id + "/reject").with(officer()).contentType(MediaType.APPLICATION_JSON)
                .content("{}")).andExpect(status().isBadRequest());
        mvc.perform(post(loan + "/files/" + id + "/reject").with(officer()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"reason\":\"" + "x".repeat(501) + "\"}")).andExpect(status().isBadRequest());
        mvc.perform(post(loan + "/files/" + id + "/reject").with(officer()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"From last year.\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.type=='PROOF_OF_INCOME')].file.status").value("REJECTED"));
        mvc.perform(get(loan + "/files").with(customer()))
                .andExpect(jsonPath("$[?(@.type=='PROOF_OF_INCOME')].file.rejectionReason").value("From last year."));
    }

    @Test
    void theStepNeedsEveryDocumentAcceptedAndNamesWhatIsMissing() throws Exception {
        String loan = newLoan("PERSONAL", "1000");
        String id = fileId(upload(loan, "IDENTITY_CARD", "a.pdf", DocumentsFixture.PDF), "IDENTITY_CARD");
        accept(loan, id, "{\"expiryDate\":\"2099-01-01\"}");

        mvc.perform(post(loan + "/documents").with(officer()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value(org.hamcrest.Matchers.containsString("Proof of income (missing)")));

        DocumentsFixture.acceptAll(mvc, loan);
        mvc.perform(post(loan + "/documents").with(officer()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("DOCUMENTS_CHECKED"));
    }

    @Test
    void afterTheStepTheDocumentsCannotChange() throws Exception {
        String loan = newLoan("PERSONAL", "1000");
        DocumentsFixture.acceptAll(mvc, loan);
        mvc.perform(post(loan + "/documents").with(officer()));

        upload(loan, "PROOF_OF_INCOME", "a.pdf", DocumentsFixture.PDF).andExpect(status().isConflict());
    }

    @Test
    void rolesAndOwnership() throws Exception {
        String loan = newLoan("PERSONAL", "1000");
        String id = fileId(upload(loan, "IDENTITY_CARD", "a.pdf", DocumentsFixture.PDF), "IDENTITY_CARD");

        // staff cannot add files, the customer cannot accept or reject
        mvc.perform(multipart(loan + "/files").file(new MockMultipartFile("file", "a.pdf", "application/pdf",
                DocumentsFixture.PDF)).param("type", "IDENTITY_CARD").with(officer())).andExpect(status().isForbidden());
        mvc.perform(post(loan + "/files/" + id + "/accept").with(customer()).contentType(MediaType.APPLICATION_JSON)
                .content("{}")).andExpect(status().isForbidden());
        mvc.perform(post(loan + "/files/" + id + "/accept").with(user("dan").roles("APPROVER"))
                .contentType(MediaType.APPLICATION_JSON).content("{}")).andExpect(status().isForbidden());
        // somebody else's loan and file are not found
        RequestPostProcessor other = user("mallory").roles("APPLICANT");
        mvc.perform(get(loan + "/files").with(other)).andExpect(status().isNotFound());
        mvc.perform(get(loan + "/files/" + id).with(other)).andExpect(status().isNotFound());
        mvc.perform(multipart(loan + "/files").file(new MockMultipartFile("file", "a.pdf", "application/pdf",
                DocumentsFixture.PDF)).param("type", "IDENTITY_CARD").with(other)).andExpect(status().isNotFound());
        // the file of another loan is not reachable through this loan
        String second = newLoan("PERSONAL", "2000");
        mvc.perform(get(second + "/files/" + id).with(customer())).andExpect(status().isNotFound());
    }
}
