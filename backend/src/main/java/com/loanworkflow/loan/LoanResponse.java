package com.loanworkflow.loan;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import com.loanworkflow.scoring.CreditProfile;
import com.loanworkflow.scoring.RiskLevel;

/** What the API returns, so domain objects are never exposed directly. */
public record LoanResponse(
        String id,
        String applicant,
        BigDecimal amount,
        LoanStatus status,
        Instant createdAt,
        Integer score,
        RiskLevel risk,
        List<String> approvedBy,
        int requiredApprovals,
        String rejectionReason,
        String rejectedBy,
        LoanTerms terms,
        int overduePayments,
        LoanType loanType,
        CreditProfile profile) {
}
