package com.loanworkflow.loan;

import java.time.Instant;

/** One status change, as the API returns it. */
public record HistoryEntry(LoanStatus from, LoanStatus to, Instant at) {
}
