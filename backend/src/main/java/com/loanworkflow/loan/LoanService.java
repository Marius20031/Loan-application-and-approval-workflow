package com.loanworkflow.loan;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import com.loanworkflow.approval.ApprovalException;
import com.loanworkflow.approval.ApprovalRequest;
import com.loanworkflow.approval.User;
import com.loanworkflow.document.DocumentCheckService;
import com.loanworkflow.persistence.entity.DocumentEntity;
import com.loanworkflow.repayment.Installment;
import com.loanworkflow.repayment.RepaymentStrategy;
import com.loanworkflow.scoring.CreditProfile;
import com.loanworkflow.scoring.RiskLevel;
import com.loanworkflow.scoring.ScoreResult;
import com.loanworkflow.scoring.ScoringStrategy;

/**
 * Facade: one simple entry point for the whole workflow, so callers do not
 * have to coordinate the state machine, scoring and approval themselves.
 */
public class LoanService {

    private final LoanApplication loan;
    private final ApprovalRequest approval;
    private final BigDecimal amount;
    private final ScoringStrategy scoring;
    private final Clock clock;
    private String id;
    private String rejectionReason;
    private String rejectedBy;
    private ScoreResult scoreResult;
    private java.time.Instant createdAt;
    private LoanTerms terms;
    private LoanType loanType = LoanType.PERSONAL;
    private CreditProfile profile;
    // When each payment was made. Payments are made in order, so the list is payment 1, 2, 3...
    private final List<Instant> paidAt = new ArrayList<>();

    public LoanService(
            LoanApplication loan,
            ApprovalRequest approval,
            BigDecimal amount,
            ScoringStrategy scoring,
            Clock clock
    ) {
        this.loan = loan;
        this.approval = approval;
        this.amount = amount;
        this.scoring = scoring;
        this.clock = clock;
        this.createdAt = clock.instant();
    }

    public LoanService(User applicant, BigDecimal amount, ScoringStrategy scoring, Clock clock) {
        this(
                new LoanApplication(clock),
                new ApprovalRequest(applicant, amount),
                amount,
                scoring,
                clock
        );
    }

    public String id() {
        return id;
    }

    /** The financial figures of the applicant, given when the loan was made or at scoring. Null when there are none. */
    public CreditProfile profile() {
        return profile;
    }

    public void setProfile(CreditProfile profile) {
        this.profile = profile;
    }

    public LoanType loanType() {
        return loanType;
    }

    public void setLoanType(LoanType loanType) {
        this.loanType = loanType != null ? loanType : LoanType.PERSONAL;
    }

    /** When the loan was created. */
    public java.time.Instant createdAt() {
        return createdAt != null ? createdAt : clock.instant();
    }

    public void setCreatedAt(java.time.Instant createdAt) {
        this.createdAt = createdAt;
    }

    public void setId(String id) {
        this.id = id;
    }

    public Clock clock() {
        return clock;
    }

    public User applicant() {
        return approval.applicant();
    }

    public ApprovalRequest approval() {
        return approval;
    }

    public LoanApplication loan() {
        return loan;
    }

    public BigDecimal amount() {
        return amount;
    }

    public ScoreResult scoreResult() {
        return scoreResult;
    }

    /** Puts back a score that was saved earlier, for example after a restart. */
    public void restoreScore(ScoreResult saved) {
        this.scoreResult = saved;
    }

    // Step 1: an officer confirms the documents are complete
    public void checkDocuments() {
        loan.moveTo(LoanStatus.DOCUMENTS_CHECKED);
    }

    // Step 1 (validated): verifies that all required documents for loanType and amount are valid
    public void checkDocuments(
            DocumentCheckService checkService,
            LoanType loanType,
            List<DocumentEntity> documents
    ) {
        checkService.verifyDocuments(loanType, amount, documents);
        loan.moveTo(LoanStatus.DOCUMENTS_CHECKED);
    }

    // Step 2: score the applicant; high risk is rejected automatically
    public void score(CreditProfile profile) {
        loan.moveTo(LoanStatus.SCORED);
        scoreResult = scoring.score(profile);
        if (scoreResult.risk() == RiskLevel.HIGH) {
            loan.moveTo(LoanStatus.REJECTED);
        }
    }

    /** The reason a person gave when they rejected the loan, or null. */
    public String rejectionReason() {
        return rejectionReason;
    }

    /** Puts back a reason that was saved earlier, for example after a restart. */
    public void restoreRejectionReason(String reason) {
        this.rejectionReason = reason;
    }

    // A person rejects the loan and says why. Only allowed before the approval is complete.
    public void reject(String reason, String by) {
        if (reason == null || reason.isBlank()) {
            throw new IllegalArgumentException("a reason is required");
        }
        loan.moveTo(LoanStatus.REJECTED);
        this.rejectionReason = reason.trim();
        this.rejectedBy = by;
    }

    /** Who rejected the loan, or null. */
    public String rejectedBy() {
        return rejectedBy;
    }

    public void restoreRejectedBy(String by) {
        this.rejectedBy = by;
    }

    // Step 3: approvers sign off; the loan is approved once enough have signed
    public void approve(User approver) {
        if (loan.status() != LoanStatus.SCORED) {
            throw new ApprovalException("Loan must be scored (and not rejected) before approval");
        }
        approval.approve(approver);
        if (approval.isFullyApproved()) {
            loan.moveTo(LoanStatus.APPROVED);
        }
    }

    // Step 4: pay the money out and start the repayment period
    public void disburse() {
        loan.moveTo(LoanStatus.DISBURSED);
        loan.moveTo(LoanStatus.REPAYING);
    }

    // Step 4 with the terms of the repayment, which are saved with the loan
    public void disburse(LoanTerms terms) {
        disburse();
        this.terms = terms;
    }

    /** How the loan is paid back, or null before the payout. */
    public LoanTerms terms() {
        return terms;
    }

    /** Puts back terms and payments that were saved earlier, for example after a restart. */
    public void restoreTerms(LoanTerms saved) {
        this.terms = saved;
    }

    public void restorePayments(List<Instant> saved) {
        paidAt.clear();
        paidAt.addAll(saved);
    }

    /** When each payment was made, in order. */
    public List<Instant> paidAt() {
        return Collections.unmodifiableList(paidAt);
    }

    /** One entry for each month, in order. Empty when the loan has no terms. */
    public List<Payment> payments() {
        if (terms == null) {
            return List.of();
        }
        LocalDate payout = payoutDate();
        if (payout == null) {
            return List.of();
        }
        LocalDate today = LocalDate.ofInstant(clock.instant(), ZoneOffset.UTC);
        List<Payment> result = new ArrayList<>();
        for (Installment row : terms.strategy().schedule(amount, terms.rate(), terms.months())) {
            // Always counted from the payout date: 31 January gives 28 February and then 31 March
            LocalDate due = payout.plusMonths(row.number());
            boolean paid = row.number() <= paidAt.size();
            Payment.Status status = paid ? Payment.Status.PAID
                    : today.isAfter(due) ? Payment.Status.OVERDUE : Payment.Status.OPEN;
            result.add(new Payment(row.number(), due, row.payment(), row.principal(), row.interest(),
                    row.remainingBalance(), status, paid ? paidAt.get(row.number() - 1) : null));
        }
        return result;
    }

    /** How many payments are late. */
    public int overduePayments() {
        return (int) payments().stream().filter(p -> p.status() == Payment.Status.OVERDUE).count();
    }

    // The customer pays one month in full. Synchronized so that a double click cannot pay two months.
    public synchronized void pay(int number) {
        if (loan.status() != LoanStatus.REPAYING) {
            throw new IllegalStateException("The loan is not being repaid.");
        }
        if (terms == null) {
            throw new IllegalStateException("This loan has no repayment terms.");
        }
        if (number < 1 || number > terms.months()) {
            throw new IllegalArgumentException("number must be from 1 to " + terms.months());
        }
        int next = paidAt.size() + 1;
        if (number < next) {
            throw new IllegalStateException("Payment " + number + " is already paid.");
        }
        if (number > next) {
            throw new IllegalStateException("Pay payment " + next + " first.");
        }
        paidAt.add(clock.instant());
        if (paidAt.size() == terms.months()) {
            loan.moveTo(LoanStatus.CLOSED);
        }
    }

    // The payout date is the time of the step to DISBURSED, so it does not have to be saved again
    private LocalDate payoutDate() {
        return loan.history().stream()
                .filter(change -> change.to() == LoanStatus.DISBURSED)
                .findFirst()
                .map(change -> LocalDate.ofInstant(change.at(), ZoneOffset.UTC))
                .orElse(null);
    }

    // Repayment plan, only available once the loan is approved
    public List<Installment> repaymentSchedule(RepaymentStrategy strategy, BigDecimal annualRatePercent, int months) {
        LoanStatus s = loan.status();
        if (s != LoanStatus.APPROVED && s != LoanStatus.DISBURSED && s != LoanStatus.REPAYING) {
            throw new IllegalStateException("Loan is not approved yet");
        }
        return strategy.schedule(amount, annualRatePercent, months);
    }
}
