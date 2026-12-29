package com.loanworkflow.document;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.stereotype.Repository;

import com.loanworkflow.persistence.entity.DocumentEntity;

@Repository
public class InMemoryLoanDocumentRepository implements LoanDocumentRepository {

    private final Map<String, List<DocumentEntity>> byLoan = new ConcurrentHashMap<>();

    @Override
    public List<DocumentEntity> findByLoan(String loanId) {
        return List.copyOf(byLoan.getOrDefault(loanId, List.of()));
    }

    @Override
    public Optional<DocumentEntity> findByLoanAndType(String loanId, DocumentType type) {
        return findByLoan(loanId).stream().filter(d -> d.getDocumentType() == type).findFirst();
    }

    @Override
    public Optional<DocumentEntity> findFile(String loanId, String fileId) {
        return findByLoan(loanId).stream().filter(d -> d.getId().equals(fileId)).findFirst();
    }

    @Override
    public synchronized DocumentEntity replace(String loanId, DocumentEntity fresh) {
        List<DocumentEntity> list = new ArrayList<>(byLoan.getOrDefault(loanId, List.of()));
        list.removeIf(d -> d.getDocumentType() == fresh.getDocumentType());
        list.add(fresh);
        byLoan.put(loanId, list);
        return fresh;
    }

    @Override
    public DocumentEntity update(DocumentEntity changed) {
        return changed;
    }
}
