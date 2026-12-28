package com.loanworkflow.loan;

import java.math.BigDecimal;

import com.loanworkflow.repayment.AnnuityStrategy;
import com.loanworkflow.repayment.FixedPrincipalStrategy;
import com.loanworkflow.repayment.RepaymentStrategy;

/** How a loan is paid back, chosen at the payout. The rate is the yearly interest in percent. */
public record LoanTerms(String method, BigDecimal rate, int months) {

    public static final String ANNUITY = "annuity";
    public static final String FIXED_PRINCIPAL = "fixed-principal";

    public LoanTerms {
        if (!ANNUITY.equals(method) && !FIXED_PRINCIPAL.equals(method)) {
            throw new IllegalArgumentException("method must be annuity or fixed-principal");
        }
        if (rate == null || rate.signum() < 0 || rate.compareTo(BigDecimal.valueOf(100)) > 0) {
            throw new IllegalArgumentException("rate must be from 0 to 100");
        }
        if (months < 1 || months > 360) {
            throw new IllegalArgumentException("months must be a whole number from 1 to 360");
        }
    }

    public RepaymentStrategy strategy() {
        return ANNUITY.equals(method) ? new AnnuityStrategy() : new FixedPrincipalStrategy();
    }
}
