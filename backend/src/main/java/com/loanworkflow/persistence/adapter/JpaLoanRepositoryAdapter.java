package com.loanworkflow.persistence.adapter;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import com.loanworkflow.approval.ApprovalRequest;
import com.loanworkflow.approval.Role;
import com.loanworkflow.approval.User;
import com.loanworkflow.loan.LoanApplication;
import com.loanworkflow.loan.LoanRepository;
import com.loanworkflow.loan.LoanService;
import com.loanworkflow.loan.LoanTerms;
import com.loanworkflow.loan.LoanStatus;
import com.loanworkflow.loan.StatusChange;
import com.loanworkflow.persistence.entity.ApprovalRecordEntity;
import com.loanworkflow.persistence.entity.LoanApplicationEntity;
import com.loanworkflow.persistence.entity.LoanPaymentEntity;
import com.loanworkflow.persistence.entity.StatusChangeEntity;
import com.loanworkflow.persistence.entity.UserEntity;
import com.loanworkflow.persistence.repository.LoanApplicationRepository;
import com.loanworkflow.persistence.repository.UserRepository;
import com.loanworkflow.scoring.RuleBasedScoringStrategy;
import com.loanworkflow.scoring.ScoreResult;
import com.loanworkflow.scoring.ScoringStrategy;

import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

/**
 * JPA adapter implementation of {@link LoanRepository}.
 * Bridges domain {@link LoanService} instances with relational database entities
 * persisted via {@link LoanApplicationRepository}.
 */
@Repository
@Primary
public class JpaLoanRepositoryAdapter implements LoanRepository {

    private final LoanApplicationRepository loanApplicationRepository;
    private final UserRepository userRepository;
    private final Clock clock;
    private final ScoringStrategy scoringStrategy;
    private final Map<String, LoanService> activeLoans = new ConcurrentHashMap<>();

    public JpaLoanRepositoryAdapter(
            LoanApplicationRepository loanApplicationRepository,
            UserRepository userRepository,
            Clock clock
    ) {
        this.loanApplicationRepository = loanApplicationRepository;
        this.userRepository = userRepository;
        this.clock = clock;
        this.scoringStrategy = new RuleBasedScoringStrategy();
    }

    @Override
    @Transactional
    public String save(LoanService loan) {
        String id = loan.id();
        if (id == null || id.isBlank()) {
            id = UUID.randomUUID().toString();
            loan.setId(id);
        }

        ensureUserExists(loan.applicant());

        LoanApplicationEntity entity = loanApplicationRepository.findById(id)
                .orElseGet(() -> {
                    LoanApplicationEntity newEntity = new LoanApplicationEntity(
                            loan.applicant().name(),
                            loan.amount()
                    );
                    newEntity.setId(loan.id());
                    return newEntity;
                });

        entity.setAmount(loan.amount());
        entity.setLoanType(loan.loanType());
        entity.setStatus(loan.loan().status());
        entity.setRejectionReason(loan.rejectionReason());
        entity.setRejectedBy(loan.rejectedBy());
        if (loan.scoreResult() != null) {
            entity.setScore(loan.scoreResult().score());
            entity.setRisk(loan.scoreResult().risk());
        }

        if (loan.approval() != null) {
            int seq = entity.getApprovals().size() + 1;
            for (String approverName : loan.approval().approvedBy()) {
                boolean alreadyRecorded = entity.getApprovals().stream()
                        .anyMatch(a -> approverName.equals(a.getApproverName()));
                if (!alreadyRecorded) {
                    ApprovalRecordEntity record = new ApprovalRecordEntity(
                            approverName,
                            seq++,
                            clock.instant()
                    );
                    entity.addApproval(record);
                }
            }
        }

        if (loan.profile() != null) {
            entity.setProfile(loan.profile().monthlyIncome(), loan.profile().monthlyDebt(),
                    loan.profile().yearsEmployed(), loan.profile().missedPayments());
        }
        if (loan.terms() != null) {
            entity.setTerms(loan.terms().method(), loan.terms().rate(), loan.terms().months());
        }
        // Only the payments that were made are saved; the unique constraint allows each number once
        for (int i = entity.getPayments().size(); i < loan.paidAt().size(); i++) {
            entity.addPayment(new LoanPaymentEntity(i + 1, loan.paidAt().get(i)));
        }

        List<StatusChange> domainHistory = loan.loan().history();
        int existingCount = entity.getStatusHistory().size();
        if (domainHistory.size() > existingCount) {
            for (int i = existingCount; i < domainHistory.size(); i++) {
                StatusChange change = domainHistory.get(i);
                StatusChangeEntity changeEntity = new StatusChangeEntity(
                        change.from(),
                        change.to(),
                        change.at(),
                        null
                );
                entity.addStatusChange(changeEntity);
            }
        }

        try {
            loanApplicationRepository.saveAndFlush(entity);
        } catch (RuntimeException e) {
            // The loan in memory has a change that is not in the database: forget it, so the next
            // read comes from the database
            activeLoans.remove(id);
            throw e;
        }
        activeLoans.put(id, loan);
        return id;
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<LoanService> findById(String id) {
        if (id == null || id.isBlank()) {
            return Optional.empty();
        }

        LoanService cached = activeLoans.get(id);
        if (cached != null) {
            return Optional.of(cached);
        }

        return loanApplicationRepository.findById(id).map(this::reconstructLoanService);
    }

    @Override
    @Transactional(readOnly = true)
    public List<LoanService> findAll(LoanStatus status, String applicant) {
        return loanApplicationRepository.search(status, applicant).stream()
                .map(entity -> {
                    LoanService cached = activeLoans.get(entity.getId());
                    return cached != null ? cached : reconstructLoanService(entity);
                })
                .toList();
    }

    /**
     * Clears the in-memory identity map cache.
     */
    public void clearCache() {
        activeLoans.clear();
    }

    private LoanService reconstructLoanService(LoanApplicationEntity entity) {
        User applicant = new User(entity.getApplicantUsername(), Role.APPLICANT);
        ApprovalRequest approval = new ApprovalRequest(applicant, entity.getAmount());

        if (entity.getApprovals() != null) {
            for (ApprovalRecordEntity record : entity.getApprovals()) {
                approval.restoreApprover(record.getApproverName());
            }
        }

        List<StatusChange> history = new ArrayList<>();
        if (entity.getStatusHistory() != null) {
            for (StatusChangeEntity changeEntity : entity.getStatusHistory()) {
                history.add(new StatusChange(
                        changeEntity.getFromStatus(),
                        changeEntity.getToStatus(),
                        changeEntity.getChangedAt()
                ));
            }
        }

        LoanApplication loanApp = new LoanApplication(clock, entity.getStatus(), history);
        LoanService loanService = new LoanService(
                loanApp,
                approval,
                entity.getAmount(),
                scoringStrategy,
                clock
        );
        loanService.setId(entity.getId());
        loanService.setCreatedAt(entity.getCreatedAt());
        loanService.setLoanType(entity.getLoanType());
        loanService.restoreRejectionReason(entity.getRejectionReason());
        loanService.restoreRejectedBy(entity.getRejectedBy());
        if (entity.getMonthlyIncome() != null && entity.getMonthlyDebt() != null
                && entity.getYearsEmployed() != null && entity.getMissedPayments() != null) {
            loanService.setProfile(new com.loanworkflow.scoring.CreditProfile(entity.getMonthlyIncome(),
                    entity.getMonthlyDebt(), entity.getYearsEmployed(), entity.getMissedPayments()));
        }
        if (entity.getTermsMethod() != null && entity.getTermsRate() != null && entity.getTermsMonths() != null) {
            loanService.restoreTerms(new LoanTerms(
                    entity.getTermsMethod(), entity.getTermsRate(), entity.getTermsMonths()));
        }
        loanService.restorePayments(entity.getPayments().stream().map(LoanPaymentEntity::getPaidAt).toList());
        if (entity.getScore() != null && entity.getRisk() != null) {
            loanService.restoreScore(new ScoreResult(entity.getScore(), entity.getRisk()));
        }
        activeLoans.put(entity.getId(), loanService);
        return loanService;
    }

    private void ensureUserExists(User user) {
        if (user == null || user.name() == null || user.name().isBlank()) {
            return;
        }
        if (!userRepository.existsByUsername(user.name())) {
            UserEntity userEntity = new UserEntity(
                    user.name(),
                    "hash_" + user.name(),
                    user.role() != null ? user.role() : Role.APPLICANT
            );
            userRepository.save(userEntity);
        }
    }
}
