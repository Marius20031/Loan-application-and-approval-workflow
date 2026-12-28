package com.loanworkflow.document;

import java.util.List;
import java.util.Optional;

import com.loanworkflow.persistence.entity.DocumentEntity;

/** Where the rows about the documents of a loan are kept. The files themselves are in the FileStorage. */
public interface LoanDocumentRepository {

    List<DocumentEntity> findByLoan(String loanId);

    Optional<DocumentEntity> findByLoanAndType(String loanId, DocumentType type);

    /** A file of this loan, or empty when the id is not there anymore (for example it was replaced). */
    Optional<DocumentEntity> findFile(String loanId, String fileId);

    /** Saves the new file of a document. The one that was there before is removed first. */
    DocumentEntity replace(String loanId, DocumentEntity fresh);

    DocumentEntity update(DocumentEntity changed);
}
