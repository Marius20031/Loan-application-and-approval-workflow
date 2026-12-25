package com.loanworkflow.loan;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.stereotype.Repository;

@Repository
public class InMemoryLoanRepository implements LoanRepository {

    // Thread-safe, because requests can arrive at the same time
    private final Map<String, LoanService> loans = new ConcurrentHashMap<>();

    @Override
    public String save(LoanService loan) {
        String id = loan.id() != null ? loan.id() : UUID.randomUUID().toString();
        loan.setId(id);
        loans.put(id, loan);
        return id;
    }

    @Override
    public Optional<LoanService> findById(String id) {
        return Optional.ofNullable(loans.get(id));
    }

    @Override
    public List<LoanService> findAll(LoanStatus status, String applicant) {
        return loans.values().stream()
                .filter(loan -> status == null || loan.loan().status() == status)
                .filter(loan -> applicant == null || applicant.equals(loan.applicant().name()))
                .sorted(Comparator.comparing(LoanService::createdAt).reversed())
                .toList();
    }
}
