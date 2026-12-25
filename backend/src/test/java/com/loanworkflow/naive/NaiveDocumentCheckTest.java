package com.loanworkflow.naive;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;

import com.loanworkflow.document.DocumentCheckService;
import com.loanworkflow.document.DocumentRequirementRegistry;
import com.loanworkflow.document.AutoLoanDocumentStrategy;
import com.loanworkflow.document.BusinessLoanDocumentStrategy;
import com.loanworkflow.document.DocumentStatus;
import com.loanworkflow.document.DocumentType;
import com.loanworkflow.document.IncompleteDocumentsException;
import com.loanworkflow.document.MortgageDocumentStrategy;
import com.loanworkflow.document.PersonalLoanDocumentStrategy;
import com.loanworkflow.loan.LoanType;
import com.loanworkflow.persistence.entity.DocumentEntity;

/**
 * The naive document rules must give the same answers as the document strategies of the patterns
 * variant. Each case runs through both and the results are compared.
 */
class NaiveDocumentCheckTest {

    private static final Instant NOW = Instant.parse("2026-06-15T12:00:00Z");

    private final DocumentCheckService patterns = new DocumentCheckService(
            new DocumentRequirementRegistry(List.of(new PersonalLoanDocumentStrategy(), new AutoLoanDocumentStrategy(),
                    new MortgageDocumentStrategy(), new BusinessLoanDocumentStrategy())),
            Clock.fixed(NOW, ZoneOffset.UTC));

    private static final BigDecimal[] AMOUNTS = {
            new BigDecimal("1000"), new BigDecimal("50000"), new BigDecimal("50001"),
            new BigDecimal("100000"), new BigDecimal("100001") };

    @Test
    void requiredDocumentsMatchThePatternsStrategiesForEveryTypeAndAmount() {
        for (LoanType type : LoanType.values()) {
            for (BigDecimal amount : AMOUNTS) {
                Set<DocumentType> expected = registry().requiredDocumentsFor(type, amount);
                assertEquals(expected, NaiveLoanEngine.requiredDocuments(type, amount), type + " " + amount);
            }
        }
    }

    @Test
    void thresholdsAreStrictlyAbove() {
        assertEquals(2, NaiveLoanEngine.requiredDocuments(LoanType.PERSONAL, new BigDecimal("50000")).size());
        assertEquals(3, NaiveLoanEngine.requiredDocuments(LoanType.PERSONAL, new BigDecimal("50001")).size());
        assertEquals(3, NaiveLoanEngine.requiredDocuments(LoanType.BUSINESS, new BigDecimal("100000")).size());
        assertEquals(4, NaiveLoanEngine.requiredDocuments(LoanType.BUSINESS, new BigDecimal("100001")).size());
    }

    @Test
    void aMissingTypeDefaultsToPersonal() {
        assertEquals(NaiveLoanEngine.requiredDocuments(LoanType.PERSONAL, new BigDecimal("1000")),
                NaiveLoanEngine.requiredDocuments(null, new BigDecimal("1000")));
    }

    @Test
    void completeVerifiedDocumentsPassInBothVariants() {
        List<Object[]> naive = new ArrayList<>();
        List<DocumentEntity> real = new ArrayList<>();
        for (DocumentType t : NaiveLoanEngine.requiredDocuments(LoanType.MORTGAGE, new BigDecimal("90000"))) {
            naive.add(new Object[] {t, DocumentStatus.VERIFIED, null});
            real.add(doc(t, DocumentStatus.VERIFIED, null));
        }
        assertDoesNotThrow(() -> NaiveLoanEngine.verifyDocuments(LoanType.MORTGAGE, new BigDecimal("90000"), naive, NOW));
        assertDoesNotThrow(() -> patterns.verifyDocuments(LoanType.MORTGAGE, new BigDecimal("90000"), real));
    }

    @Test
    void missingPendingAndExpiredDocumentsGiveTheSameIssuesInBothVariants() {
        BigDecimal amount = new BigDecimal("60000");   // personal above 50,000: identity, income, collateral
        List<Object[]> naive = new ArrayList<>();
        List<DocumentEntity> real = new ArrayList<>();
        // identity: verified but expired; income: pending; collateral: missing
        naive.add(new Object[] {DocumentType.IDENTITY_CARD, DocumentStatus.VERIFIED, NOW.minusSeconds(60)});
        real.add(doc(DocumentType.IDENTITY_CARD, DocumentStatus.VERIFIED, NOW.minusSeconds(60)));
        naive.add(new Object[] {DocumentType.PROOF_OF_INCOME, DocumentStatus.PENDING, null});
        real.add(doc(DocumentType.PROOF_OF_INCOME, DocumentStatus.PENDING, null));

        IncompleteDocumentsException a = assertThrows(IncompleteDocumentsException.class,
                () -> NaiveLoanEngine.verifyDocuments(LoanType.PERSONAL, amount, naive, NOW));
        IncompleteDocumentsException b = assertThrows(IncompleteDocumentsException.class,
                () -> patterns.verifyDocuments(LoanType.PERSONAL, amount, real));

        assertEquals(3, a.getMissingOrInvalidDocuments().size());
        assertEquals(sorted(b.getMissingOrInvalidDocuments()), sorted(a.getMissingOrInvalidDocuments()));
        assertEquals(b.getMessage(), a.getMessage());
        assertTrue(a.getMissingOrInvalidDocuments().stream().anyMatch(s -> s.contains("EXPIRED")));
    }

    @Test
    void noDocumentsAtAllIsHandled() {
        assertThrows(IncompleteDocumentsException.class,
                () -> NaiveLoanEngine.verifyDocuments(LoanType.AUTO, new BigDecimal("8000"), null, NOW));
    }

    private DocumentRequirementRegistry registry() {
        return new DocumentRequirementRegistry(List.of(new PersonalLoanDocumentStrategy(), new AutoLoanDocumentStrategy(),
                new MortgageDocumentStrategy(), new BusinessLoanDocumentStrategy()));
    }

    private static DocumentEntity doc(DocumentType type, DocumentStatus status, Instant expiry) {
        DocumentEntity d = new DocumentEntity(type, type.name().toLowerCase() + ".pdf");
        d.setStatus(status);
        d.setExpiryDate(expiry);
        return d;
    }

    private static List<String> sorted(List<String> l) {
        List<String> copy = new ArrayList<>(l);
        copy.sort(String::compareTo);
        return copy;
    }
}
