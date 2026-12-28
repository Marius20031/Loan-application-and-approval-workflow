package com.loanworkflow.persistence.repository;

import java.util.List;
import java.util.Optional;

import com.loanworkflow.document.DocumentStatus;
import com.loanworkflow.document.DocumentType;
import com.loanworkflow.persistence.entity.DocumentEntity;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface DocumentRepository extends JpaRepository<DocumentEntity, String> {

    List<DocumentEntity> findByLoanApplicationId(String loanId);

    List<DocumentEntity> findByLoanApplicationIdAndStatus(String loanId, DocumentStatus status);

    Optional<DocumentEntity> findByLoanApplicationIdAndDocumentType(String loanId, DocumentType type);

    Optional<DocumentEntity> findByIdAndLoanApplicationId(String id, String loanId);

    long countByLoanApplicationIdAndStatus(String loanId, DocumentStatus status);
}
