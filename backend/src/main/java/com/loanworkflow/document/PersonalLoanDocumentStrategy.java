package com.loanworkflow.document;

import java.math.BigDecimal;
import java.util.EnumSet;
import java.util.Set;

import com.loanworkflow.loan.LoanType;

import org.springframework.stereotype.Component;

/**
 * Document requirements strategy for personal unsecured loans.
 * Every loan type needs the identity card and the proof of income.
 */
@Component
public class PersonalLoanDocumentStrategy implements DocumentRequirementStrategy {

    @Override
    public boolean supports(LoanType loanType) {
        return loanType == LoanType.PERSONAL;
    }

    @Override
    public Set<DocumentType> requiredDocuments(BigDecimal amount) {
        return EnumSet.of(DocumentType.IDENTITY_CARD, DocumentType.PROOF_OF_INCOME);
    }
}
