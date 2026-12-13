package com.loanworkflow.naive;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import com.loanworkflow.document.DocumentStatus;
import com.loanworkflow.document.DocumentType;
import com.loanworkflow.document.IncompleteDocumentsException;
import com.loanworkflow.loan.LoanEngine;
import com.loanworkflow.loan.LoanResponse;
import com.loanworkflow.loan.LoanStatus;
import com.loanworkflow.loan.LoanType;
import com.loanworkflow.loan.ScoreResponse;
import com.loanworkflow.repayment.Installment;
import com.loanworkflow.scoring.RiskLevel;

/** The whole loan flow in one class: store, scoring, approval, repayment and notifications. */
@Service
@ConditionalOnProperty(name = "loan.variant", havingValue = "naive")
public class NaiveLoanEngine implements LoanEngine {

    // One store shared by the whole application
    static final Map<String, Loan> LOANS = new ConcurrentHashMap<>();
    static int emailsSent = 0;
    static int smsSent = 0;

    /** For the measurements only: empties the shared store and the counters. */
    public static void resetForMeasurement() {
        LOANS.clear();
        emailsSent = 0;
        smsSent = 0;
    }

    /** For the measurements only: how many notifications were counted. */
    public static int notificationsCounted() {
        return emailsSent;
    }

    static class Loan {
        String applicant;
        BigDecimal amount;
        String status = "SUBMITTED";
        Set<String> approvers = new HashSet<>();
        int score;
        String risk;
        List<String[]> history = new ArrayList<>();   // {from, to, time}
    }

    @Override
    public LoanResponse create(String applicant, BigDecimal amount) {
        if (applicant == null || applicant.isBlank() || amount == null || amount.signum() <= 0) {
            throw new IllegalArgumentException("applicant and positive amount required");
        }
        Loan loan = new Loan();
        loan.applicant = applicant;
        loan.amount = amount;
        String id = UUID.randomUUID().toString();
        LOANS.put(id, loan);
        return response(id, loan);
    }

    @Override
    public LoanResponse get(String id) {
        return response(id, find(id));
    }

    @Override
    public LoanResponse checkDocuments(String id) {
        Loan loan = find(id);
        synchronized (loan) {
            if (!loan.status.equals("SUBMITTED")) {
                throw new IllegalStateException("Cannot move loan from " + loan.status + " to DOCUMENTS_CHECKED");
            }
            changeStatus(loan, "DOCUMENTS_CHECKED");
            notifyAll(id, loan.status);
        }
        return response(id, loan);
    }

    @Override
    public ScoreResponse score(String id, BigDecimal income, BigDecimal debt, int years, int missed) {
        Loan loan = find(id);
        if (income == null || income.signum() <= 0) {
            throw new IllegalArgumentException("monthlyIncome must be positive");
        }
        if (debt == null || debt.signum() < 0) {
            throw new IllegalArgumentException("monthlyDebt must not be negative");
        }
        if (years < 0 || missed < 0) {
            throw new IllegalArgumentException("yearsEmployed and missedPayments must not be negative");
        }
        synchronized (loan) {
            if (!loan.status.equals("DOCUMENTS_CHECKED")) {
                throw new IllegalStateException("Cannot move loan from " + loan.status + " to SCORED");
            }
            int score = 500;
            BigDecimal dti = debt.divide(income, MathContext.DECIMAL64);
            if (dti.compareTo(new BigDecimal("0.20")) < 0) {
                score += 150;
            } else if (dti.compareTo(new BigDecimal("0.40")) < 0) {
                score += 50;
            } else {
                score -= 100;
            }
            score += Math.min(years, 10) * 10;
            score -= missed * 75;
            if (debt.compareTo(income) > 0) {
                score -= 50;   // debt above income
            }
            if (score < 300) {
                score = 300;
            }
            if (score > 850) {
                score = 850;
            }
            String risk;
            if (score >= 700) {
                risk = "LOW";
            } else if (score >= 550) {
                risk = "MEDIUM";
            } else {
                risk = "HIGH";
            }
            loan.score = score;
            loan.risk = risk;
            changeStatus(loan, risk.equals("HIGH") ? "REJECTED" : "SCORED");
            notifyAll(id, loan.status);
            return new ScoreResponse(id, LoanStatus.valueOf(loan.status), score, RiskLevel.valueOf(risk));
        }
    }

    @Override
    public LoanResponse approve(String id, String approver) {
        if (approver == null || approver.isBlank()) {
            throw new IllegalArgumentException("approver is required");
        }
        Loan loan = find(id);
        synchronized (loan) {
            if (!loan.status.equals("SCORED")) {
                throw new IllegalStateException("Loan must be scored (and not rejected) before approval");
            }
            if (approver.equals(loan.applicant)) {
                throw new IllegalStateException("Applicants cannot approve their own loan");
            }
            if (!loan.approvers.add(approver)) {
                throw new IllegalStateException(approver + " has already approved this loan");
            }
            int required = loan.amount.compareTo(new BigDecimal("10000")) > 0 ? 2 : 1;
            if (loan.approvers.size() >= required) {
                changeStatus(loan, "APPROVED");
                notifyAll(id, loan.status);
            }
        }
        return response(id, loan);
    }

    @Override
    public LoanResponse disburse(String id) {
        Loan loan = find(id);
        synchronized (loan) {
            if (!loan.status.equals("APPROVED")) {
                throw new IllegalStateException("Cannot move loan from " + loan.status + " to DISBURSED");
            }
            // The money goes out and the repayment starts: two status changes, like the patterns variant
            changeStatus(loan, "DISBURSED");
            notifyAll(id, loan.status);
            changeStatus(loan, "REPAYING");
            notifyAll(id, loan.status);
        }
        return response(id, loan);
    }

    @Override
    public LoanResponse hold(String id) {
        Loan loan = find(id);
        synchronized (loan) {
            if (!loan.status.equals("SCORED")) {
                throw new IllegalStateException("Cannot move loan from " + loan.status + " to ON_HOLD");
            }
            changeStatus(loan, "ON_HOLD");
            notifyAll(id, loan.status);
        }
        return response(id, loan);
    }

    @Override
    public List<Installment> schedule(String id, String method, BigDecimal rate, int months) {
        if (rate.signum() < 0 || months <= 0) {
            throw new IllegalArgumentException("rate must not be negative and months must be positive");
        }
        Loan loan = find(id);
        if (!method.equals("annuity") && !method.equals("fixed-principal") && !method.equals("bullet")) {
            throw new IllegalArgumentException("method must be annuity, fixed-principal or bullet");
        }
        if (!loan.status.equals("APPROVED") && !loan.status.equals("REPAYING")) {
            throw new IllegalStateException("Loan is not approved yet");
        }
        BigDecimal principal = loan.amount;
        BigDecimal monthlyRate = rate.divide(BigDecimal.valueOf(1200), MathContext.DECIMAL64);
        List<Installment> result = new ArrayList<>();
        BigDecimal balance = principal;
        if (method.equals("annuity")) {
            BigDecimal payment;
            if (monthlyRate.signum() == 0) {
                payment = principal.divide(BigDecimal.valueOf(months), 2, RoundingMode.HALF_UP);
            } else {
                BigDecimal factor = BigDecimal.ONE.add(monthlyRate).pow(months, MathContext.DECIMAL64);
                BigDecimal denominator = BigDecimal.ONE.subtract(BigDecimal.ONE.divide(factor, MathContext.DECIMAL64));
                payment = principal.multiply(monthlyRate).divide(denominator, MathContext.DECIMAL64)
                        .setScale(2, RoundingMode.HALF_UP);
            }
            for (int i = 1; i <= months; i++) {
                BigDecimal interest = balance.multiply(monthlyRate).setScale(2, RoundingMode.HALF_UP);
                BigDecimal part = payment.subtract(interest);
                if (i == months) {
                    part = balance;
                }
                balance = balance.subtract(part);
                result.add(new Installment(i, part.add(interest), part, interest, balance));
            }
        } else if (method.equals("bullet")) {
            BigDecimal interest = principal.multiply(monthlyRate).setScale(2, RoundingMode.HALF_UP);
            for (int i = 1; i <= months; i++) {
                boolean last = i == months;
                BigDecimal thisPart = last ? principal : BigDecimal.ZERO;
                BigDecimal left = last ? BigDecimal.ZERO : principal;
                result.add(new Installment(i, thisPart.add(interest), thisPart, interest, left));
            }
        } else {
            BigDecimal part = principal.divide(BigDecimal.valueOf(months), 2, RoundingMode.HALF_UP);
            for (int i = 1; i <= months; i++) {
                BigDecimal interest = balance.multiply(monthlyRate).setScale(2, RoundingMode.HALF_UP);
                BigDecimal thisPart = (i == months) ? balance : part;
                balance = balance.subtract(thisPart);
                result.add(new Installment(i, thisPart.add(interest), thisPart, interest, balance));
            }
        }
        return result;
    }

    // Every status change sends an e-mail and an SMS
    private void notifyAll(String id, String status) {
        emailsSent++;
        smsSent++;
    }

    /** Sets the new status and writes it to the loan's history, like the patterns variant does. */
    private void changeStatus(Loan loan, String next) {
        loan.history.add(new String[] {loan.status, next, Instant.now(Clock.systemUTC()).toString()});
        loan.status = next;
    }

    /** The status changes of a loan, oldest first: {from, to, time}. */
    public List<String[]> history(String id) {
        Loan loan = find(id);
        synchronized (loan) {
            return Collections.unmodifiableList(new ArrayList<>(loan.history));
        }
    }

    /**
     * The documents a loan type needs, same rules as the document strategies of the patterns variant.
     * Personal: identity, income, and collateral above 50,000. Auto: identity, income, collateral.
     * Mortgage: identity, income, deed, tax record. Business: identity, financial statement,
     * tax record, and collateral above 100,000.
     */
    public static Set<DocumentType> requiredDocuments(LoanType type, BigDecimal amount) {
        LoanType t = type == null ? LoanType.PERSONAL : type;
        Set<DocumentType> required;
        if (t == LoanType.PERSONAL) {
            required = EnumSet.of(DocumentType.IDENTITY_CARD, DocumentType.PROOF_OF_INCOME);
            if (amount != null && amount.compareTo(new BigDecimal("50000")) > 0) {
                required.add(DocumentType.COLLATERAL_PROOF);
            }
        } else if (t == LoanType.AUTO) {
            required = EnumSet.of(DocumentType.IDENTITY_CARD, DocumentType.PROOF_OF_INCOME, DocumentType.COLLATERAL_PROOF);
        } else if (t == LoanType.MORTGAGE) {
            required = EnumSet.of(DocumentType.IDENTITY_CARD, DocumentType.PROOF_OF_INCOME,
                    DocumentType.PROPERTY_DEED, DocumentType.TAX_RECORD);
        } else {
            required = EnumSet.of(DocumentType.IDENTITY_CARD, DocumentType.FINANCIAL_STATEMENT, DocumentType.TAX_RECORD);
            if (amount != null && amount.compareTo(new BigDecimal("100000")) > 0) {
                required.add(DocumentType.COLLATERAL_PROOF);
            }
        }
        return required;
    }

    /**
     * Checks submitted documents for a loan type and amount. A document counts only if it is VERIFIED and has not
     * expired. Throws IncompleteDocumentsException with one line per problem, like the patterns variant.
     * A submitted document is {type, status, expiry}: expiry may be null.
     */
    public static void verifyDocuments(LoanType type, BigDecimal amount, List<Object[]> documents, Instant now) {
        List<Object[]> docs = documents == null ? new ArrayList<>() : documents;
        List<String> issues = new ArrayList<>();
        for (DocumentType required : requiredDocuments(type, amount)) {
            boolean ok = false;
            List<String> statuses = new ArrayList<>();
            for (Object[] d : docs) {
                if (d[0] != required) {
                    continue;
                }
                DocumentStatus status = (DocumentStatus) d[1];
                Instant expiry = (Instant) d[2];
                if (expiry != null && expiry.isBefore(now)) {
                    status = DocumentStatus.EXPIRED;
                }
                if (status == DocumentStatus.VERIFIED) {
                    ok = true;
                } else {
                    statuses.add(status.name());
                }
            }
            if (ok) {
                continue;
            }
            if (statuses.isEmpty()) {
                issues.add("Missing required document: " + required.name());
            } else {
                issues.add("Document " + required.name() + " is present but not verified (status: "
                        + String.join(", ", statuses) + ")");
            }
        }
        if (!issues.isEmpty()) {
            throw new IncompleteDocumentsException(
                    "Document check failed: " + issues.size() + " requirement(s) not satisfied", issues);
        }
    }

    private Loan find(String id) {
        Loan loan = LOANS.get(id);
        if (loan == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "loan not found");
        }
        return loan;
    }

    private LoanResponse response(String id, Loan loan) {
        String status = loan.status.equals("REPAYING") ? "REPAYING" : loan.status;
        return new LoanResponse(id, LoanStatus.valueOf(status), loan.amount);
    }
}
