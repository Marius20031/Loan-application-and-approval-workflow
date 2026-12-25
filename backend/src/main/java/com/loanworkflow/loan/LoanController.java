package com.loanworkflow.loan;

import java.math.BigDecimal;
import java.net.URI;
import java.time.Clock;
import java.util.List;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import com.loanworkflow.approval.Role;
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

    public record CreateLoanRequest(String applicant, BigDecimal amount) {
    }

    public record ApproveRequest(String approver) {
    }

    public record RejectRequest(String reason) {
    }

    private final LoanRepository repository;

    public LoanController(LoanRepository repository) {
        this.repository = repository;
    }

    // A new application is saved and starts as SUBMITTED
    @PostMapping("/loans")
    public ResponseEntity<?> create(@RequestBody CreateLoanRequest request) {
        if (request.applicant() == null || request.applicant().isBlank()
                || request.amount() == null || request.amount().signum() <= 0) {
            return ResponseEntity.badRequest().body(Map.of("error", "applicant and positive amount required"));
        }
        LoanService loan = new LoanService(
                new User(request.applicant(), Role.APPLICANT),
                request.amount(),
                new RuleBasedScoringStrategy(),
                Clock.systemUTC());
        String id = repository.save(loan);
        return ResponseEntity.created(URI.create("/loans/" + id)).body(toResponse(id, loan));
    }

    // List of loans, newest first. Both filters are optional.
    @GetMapping("/loans")
    public List<LoanResponse> list(@RequestParam(required = false) String status,
                                   @RequestParam(required = false) String applicant) {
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
    public List<HistoryEntry> history(@PathVariable String id) {
        return find(id).loan().history().stream()
                .map(change -> new HistoryEntry(change.from(), change.to(), change.at()))
                .toList();
    }

    @GetMapping("/loans/{id}")
    public ResponseEntity<LoanResponse> get(@PathVariable String id) {
        return repository.findById(id)
                .map(loan -> ResponseEntity.ok(toResponse(id, loan)))
                .orElse(ResponseEntity.notFound().build());
    }

    // An officer confirms the documents are complete
    @PostMapping("/loans/{id}/documents")
    public LoanResponse checkDocuments(@PathVariable String id) {
        LoanService loan = find(id);
        loan.checkDocuments();
        repository.save(loan);
        return toResponse(id, loan);
    }

    // The applicant's finances are scored; a HIGH risk loan is rejected right away
    @PostMapping("/loans/{id}/score")
    public ScoreResponse score(@PathVariable String id, @RequestBody CreditProfile profile) {
        LoanService loan = find(id);
        loan.score(profile);
        repository.save(loan);
        ScoreResult result = loan.scoreResult();
        return new ScoreResponse(id, loan.loan().status(), result.score(), result.risk());
    }

    // An approver signs off. Large loans need two different approvers.
    @PostMapping("/loans/{id}/approve")
    public LoanResponse approve(@PathVariable String id, @RequestBody ApproveRequest request) {
        if (request.approver() == null || request.approver().isBlank()) {
            throw new IllegalArgumentException("approver is required");
        }
        LoanService loan = find(id);
        loan.approve(new User(request.approver(), Role.APPROVER));
        repository.save(loan);
        return toResponse(id, loan);
    }

    // An approver says no and gives a reason
    @PostMapping("/loans/{id}/reject")
    public LoanResponse reject(@PathVariable String id, @RequestBody RejectRequest request) {
        LoanService loan = find(id);
        loan.reject(request.reason());
        repository.save(loan);
        return toResponse(id, loan);
    }

    // The money is paid out and the repayment period starts
    @PostMapping("/loans/{id}/disburse")
    public LoanResponse disburse(@PathVariable String id) {
        LoanService loan = find(id);
        loan.disburse();
        repository.save(loan);
        return toResponse(id, loan);
    }

    // Repayment plan for an approved loan. method = annuity or fixed-principal.
    @GetMapping("/loans/{id}/schedule")
    public List<Installment> schedule(@PathVariable String id,
                                      @RequestParam(defaultValue = "annuity") String method,
                                      @RequestParam BigDecimal rate,
                                      @RequestParam int months) {
        if (rate.signum() < 0 || months <= 0) {
            throw new IllegalArgumentException("rate must not be negative and months must be positive");
        }
        return find(id).repaymentSchedule(strategyFor(method), rate, months);
    }

    private static RepaymentStrategy strategyFor(String method) {
        return switch (method) {
            case "annuity" -> new AnnuityStrategy();
            case "fixed-principal" -> new FixedPrincipalStrategy();
            default -> throw new IllegalArgumentException("method must be annuity or fixed-principal");
        };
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
                loan.rejectionReason());
    }
}
