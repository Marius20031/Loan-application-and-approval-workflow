package com.loanworkflow.document;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.util.List;
import java.util.Set;

import com.loanworkflow.loan.LoanType;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class DocumentRequirementStrategyTest {

    private DocumentRequirementRegistry registry;

    @BeforeEach
    void setUp() {
        registry = new DocumentRequirementRegistry(List.of(
                new PersonalLoanDocumentStrategy(),
                new AutoLoanDocumentStrategy(),
                new MortgageDocumentStrategy(),
                new BusinessLoanDocumentStrategy()
        ));
    }

    @ParameterizedTest
    @CsvSource({"PERSONAL, 1000", "PERSONAL, 55000", "AUTO, 30000", "MORTGAGE, 120000", "BUSINESS, 50000",
            "BUSINESS, 150000"})
    void everyLoanTypeAndAmountNeedsOnlyTheIdentityCardAndTheProofOfIncome(LoanType type, String amount) {
        assertEquals(Set.of(DocumentType.IDENTITY_CARD, DocumentType.PROOF_OF_INCOME),
                registry.requiredDocumentsFor(type, new BigDecimal(amount)));
    }

    @Test
    void strategySupportsMatchesLoanTypes() {
        PersonalLoanDocumentStrategy personal = new PersonalLoanDocumentStrategy();
        assertTrue(personal.supports(LoanType.PERSONAL));
        assertFalse(personal.supports(LoanType.MORTGAGE));
    }
}
