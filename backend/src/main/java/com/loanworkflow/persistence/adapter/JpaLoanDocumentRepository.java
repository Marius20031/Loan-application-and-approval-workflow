package com.loanworkflow.persistence.adapter;

import java.util.List;
import java.util.Optional;

import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import com.loanworkflow.document.DocumentType;
import com.loanworkflow.document.LoanDocumentRepository;
import com.loanworkflow.persistence.entity.DocumentEntity;
import com.loanworkflow.persistence.repository.DocumentRepository;
import com.loanworkflow.persistence.repository.LoanApplicationRepository;

@Repository
@Primary
public class JpaLoanDocumentRepository implements LoanDocumentRepository {

    private final DocumentRepository documents;
    private final LoanApplicationRepository loans;

    public JpaLoanDocumentRepository(DocumentRepository documents, LoanApplicationRepository loans) {
        this.documents = documents;
        this.loans = loans;
    }

    @Override
    @Transactional(readOnly = true)
    public List<DocumentEntity> findByLoan(String loanId) {
        return documents.findByLoanApplicationId(loanId);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<DocumentEntity> findByLoanAndType(String loanId, DocumentType type) {
        return documents.findByLoanApplicationIdAndDocumentType(loanId, type);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<DocumentEntity> findFile(String loanId, String fileId) {
        return documents.findByIdAndLoanApplicationId(fileId, loanId);
    }

    @Override
    @Transactional
    public DocumentEntity replace(String loanId, DocumentEntity fresh) {
        // Delete and flush first, or Hibernate inserts before it deletes and the unique constraint fails
        documents.findByLoanApplicationIdAndDocumentType(loanId, fresh.getDocumentType()).ifPresent(old -> {
            documents.delete(old);
            documents.flush();
        });
        fresh.setLoanApplication(loans.getReferenceById(loanId));
        return documents.saveAndFlush(fresh);
    }

    @Override
    @Transactional
    public DocumentEntity update(DocumentEntity changed) {
        return documents.saveAndFlush(changed);
    }
}
