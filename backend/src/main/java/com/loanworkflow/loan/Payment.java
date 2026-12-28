package com.loanworkflow.loan;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

/** One month of a loan that was paid out: the amounts of the schedule and whether it was paid. */
public record Payment(
        int number,
        LocalDate dueDate,
        BigDecimal payment,
        BigDecimal principal,
        BigDecimal interest,
        BigDecimal remainingBalance,
        Status status,
        Instant paidAt) {

    public enum Status { PAID, OVERDUE, OPEN }
}
