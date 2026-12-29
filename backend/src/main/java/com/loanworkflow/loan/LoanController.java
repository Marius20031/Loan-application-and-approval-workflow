package com.loanworkflow.loan;

import java.math.BigDecimal;
import java.net.URI;
import java.time.Clock;
import java.util.List;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import com.loanworkflow.approval.Role;
import com.loanworkflow.document.DocumentService;
import com.loanworkflow.approval.User;
import com.loanworkflow.repayment.AnnuityStrategy;
import com.loanworkflow.repayment.FixedPrincipalStrategy;
import com.loanworkflow.repayment.Installment;
import com.loanworkflow.repayment.RepaymentStrategy;
import com.loanworkflow.scoring.CreditProfile;
import com.loanworkflow.scoring.RuleBasedScoringStrategy;
import com.loanworkflow.scoring.ScoreResult;

@RestController
public class LoanController {

    public record CreateLoanRequest(String applicant, BigDecimal amount, String loanType,
                                    BigDecimal monthlyIncome, BigDecimal monthlyDebt,
                                    Integer yearsEmployed, Integer missedPayments) {
    }

    public record RejectRequest(String reason) {
    }

    public record DisburseRequest(String method, BigDecimal rate, Integer months) {
    }

    // number is a whole number: a value like 1.5 is refused instead of being cut to 1
    public record PayRequest(Integer number) {
    }

    private final LoanRepository repository;
    private final DocumentService documents;

    public LoanController(LoanRepository repository, DocumentService documents) {
        this.repository = repository;
        this.documents = documents;
    }

    // A new application is saved and starts as SUBMITTED
    @PostMapping("/loans")
    public ResponseEntity<?> create(@RequestBody CreateLoanRequest request, Authentication who) {
        if (request.amount() == null || request.amount().signum() <= 0) {
            return ResponseEntity.badRequest().body(Map.of("error", "a positive amount is required"));
        }
        // The applicant is the person who is signed in; "applicant" in the body is ignored
        LoanService loan = new LoanService(
                new User(who.getName(), Role.APPLICANT),
                request.amount(),
                new RuleBasedScoringStrategy(),
                Clock.systemUTC());
        loan.setLoanType(loanTypeFrom(request.loanType()));
        loan.setProfile(profileFrom(request));
        String id = repository.save(loan);
        return ResponseEntity.created(URI.create("/loans/" + id)).body(toResponse(id, loan));
    }

    // List of loans, newest first. Both filters are optional.
    @GetMapping("/loans")
    public List<LoanResponse> list(@RequestParam(required = false) String status,
                                   @RequestParam(required = false) String applicant,
                                   Authentication who) {
        if (isApplicant(who)) {
            applicant = who.getName();
        }
        LoanStatus wanted = null;
        if (status != null && !status.isBlank()) {
            try {
                wanted = LoanStatus.valueOf(status);
            } catch (IllegalArgumentException e) {
                throw new IllegalArgumentException("unknown status: " + status);
            }
        }
        return repository.findAll(wanted, applicant == null || applicant.isBlank() ? null : applicant)
                .stream()
                .map(loan -> toResponse(loan.id(), loan))
                .toList();
    }

    // What happened to a loan and when, oldest first
    @GetMapping("/loans/{id}/history")
    public List<HistoryEntry> history(@PathVariable String id, Authentication who) {
        return findFor(id, who).loan().history().stream()
                .map(change -> new HistoryEntry(change.from(), change.to(), change.at()))
                .toList();
    }

    @GetMapping("/loans/{id}")
    public LoanResponse get(@PathVariable String id, Authentication who) {
        return toResponse(id, findFor(id, who));
    }

    // An officer confirms the documents are complete
    @PostMapping("/loans/{id}/documents")
    public LoanResponse checkDocuments(@PathVariable String id) {
        LoanService loan = find(id);
        // Every document the loan needs has to be accepted first
        documents.check(id, loan);
        repository.save(loan);
        return toResponse(id, loan);
    }

    // The applicant's finances are scored; a HIGH risk loan is rejected right away
    @PostMapping("/loans/{id}/score")
    public ScoreResponse score(@PathVariable String id, @RequestBody(required = false) CreditProfile profile) {
        LoanService loan = find(id);
        // The figures the customer gave are used. Figures in the body replace them, for example after a check.
        CreditProfile used = profile != null ? profile : loan.profile();
        if (used == null) {
            throw new IllegalArgumentException("This loan has no financial figures. Send them in the body.");
        }
        loan.score(used);
        loan.setProfile(used);
        repository.save(loan);
        ScoreResult result = loan.scoreResult();
        return new ScoreResponse(id, loan.loan().status(), result.score(), result.risk());
    }

    // An approver signs off. Large loans need two different approvers.
    @PostMapping("/loans/{id}/approve")
    public LoanResponse approve(@PathVariable String id, Authentication who) {
        LoanService loan = find(id);
        // The approver is the person who is signed in; "approver" in the body is ignored
        loan.approve(new User(who.getName(), Role.APPROVER));
        repository.save(loan);
        return toResponse(id, loan);
    }

    // An approver says no and gives a reason
    @PostMapping("/loans/{id}/reject")
    public LoanResponse reject(@PathVariable String id, @RequestBody RejectRequest request, Authentication who) {
        LoanService loan = find(id);
        loan.reject(request.reason(), who.getName());
        repository.save(loan);
        return toResponse(id, loan);
    }

    // The money is paid out and the repayment period starts
    @PostMapping("/loans/{id}/disburse")
    public LoanResponse disburse(@PathVariable String id, @RequestBody DisburseRequest request) {
        if (request.months() == null) {
            throw new IllegalArgumentException("months must be a whole number from 1 to 360");
        }
        // Wrong terms are refused before the loan changes
        LoanTerms terms = new LoanTerms(request.method(), request.rate(), request.months());
        LoanService loan = find(id);
        loan.disburse(terms);
        repository.save(loan);
        return toResponse(id, loan);
    }

    // Repayment plan for an approved loan. method = annuity or fixed-principal.
    @GetMapping("/loans/{id}/schedule")
    public List<Installment> schedule(@PathVariable String id,
                                      @RequestParam(defaultValue = "annuity") String method,
                                      @RequestParam BigDecimal rate,
                                      @RequestParam int months,
                                      Authentication who) {
        if (rate.signum() < 0 || months <= 0) {
            throw new IllegalArgumentException("rate must not be negative and months must be positive");
        }
        return findFor(id, who).repaymentSchedule(strategyFor(method), rate, months);
    }

    // One entry for each month: what is due, when, and whether it was paid
    @GetMapping("/loans/{id}/payments")
    public List<Payment> payments(@PathVariable String id, Authentication who) {
        return findFor(id, who).payments();
    }

    // The customer pays the next month in full. No real money moves.
    @PostMapping("/loans/{id}/payments")
    public LoanResponse pay(@PathVariable String id, @RequestBody PayRequest request, Authentication who) {
        if (request.number() == null) {
            throw new IllegalArgumentException("number is required");
        }
        LoanService loan = findFor(id, who);
        loan.pay(request.number());
        repository.save(loan);
        return toResponse(id, loan);
    }

    private static RepaymentStrategy strategyFor(String method) {
        return switch (method) {
            case "annuity" -> new AnnuityStrategy();
            case "fixed-principal" -> new FixedPrincipalStrategy();
            default -> throw new IllegalArgumentException("method must be annuity or fixed-principal");
        };
    }

    // The four figures come together or not at all. Without them the officer gives them at scoring.
    private static CreditProfile profileFrom(CreateLoanRequest r) {
        if (r.monthlyIncome() == null && r.monthlyDebt() == null && r.yearsEmployed() == null
                && r.missedPayments() == null) {
            return null;
        }
        if (r.monthlyIncome() == null || r.monthlyDebt() == null || r.yearsEmployed() == null
                || r.missedPayments() == null) {
            throw new IllegalArgumentException(
                    "Give all four figures: monthlyIncome, monthlyDebt, yearsEmployed and missedPayments.");
        }
        return new CreditProfile(r.monthlyIncome(), r.monthlyDebt(), r.yearsEmployed(), r.missedPayments());
    }

    // Without a loan type the loan is PERSONAL
    private static LoanType loanTypeFrom(String value) {
        if (value == null || value.isBlank()) {
            return LoanType.PERSONAL;
        }
        try {
            return LoanType.valueOf(value);
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("unknown loan type: " + value);
        }
    }

    private static boolean isApplicant(Authentication who) {
        return who.getAuthorities().stream().anyMatch(a -> a.getAuthority().equals("ROLE_APPLICANT"));
    }

    /** Like find, but an applicant gets "not found" for somebody else's loan, so it is not revealed. */
    private LoanService findFor(String id, Authentication who) {
        LoanService loan = find(id);
        if (isApplicant(who) && !who.getName().equals(loan.applicant().name())) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "loan not found");
        }
        return loan;
    }

    private LoanService find(String id) {
        return repository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "loan not found"));
    }

    private static LoanResponse toResponse(String id, LoanService loan) {
        ScoreResult score = loan.scoreResult();
        return new LoanResponse(
                id,
                loan.applicant().name(),
                loan.amount(),
                loan.loan().status(),
                loan.createdAt(),
                score != null ? score.score() : null,
                score != null ? score.risk() : null,
                List.copyOf(loan.approval().approvedBy()),
                loan.approval().requiredApprovals(),
                loan.rejectionReason(),
                loan.rejectedBy(),
                loan.terms(),
                loan.overduePayments(),
                loan.loanType(),
                loan.profile());
    }
}
