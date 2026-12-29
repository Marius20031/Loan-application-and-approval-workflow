package com.loanworkflow.document;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneOffset;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import com.loanworkflow.loan.LoanService;
import com.loanworkflow.loan.LoanStatus;
import com.loanworkflow.persistence.entity.DocumentEntity;
import com.loanworkflow.storage.FileStorage;
import com.loanworkflow.storage.StorageUnavailableException;

/** The documents of a loan: what is needed, adding and opening the files. The row is in the database, the file in the storage. */
@Service
public class DocumentService {

    private static final Logger log = LoggerFactory.getLogger(DocumentService.class);

    static final int MAX_BYTES = 5 * 1024 * 1024;

    private final LoanDocumentRepository documents;
    private final FileStorage storage;
    private final DocumentRequirementRegistry registry;
    private final DocumentCheckService checkService;
    private final Clock clock;

    public DocumentService(LoanDocumentRepository documents, FileStorage storage,
                           DocumentRequirementRegistry registry, DocumentCheckService checkService, Clock clock) {
        this.documents = documents;
        this.storage = storage;
        this.registry = registry;
        this.checkService = checkService;
        this.clock = clock;
    }

    /** One entry for each document the loan needs, in the same order every time. */
    public List<DocumentView> list(String loanId, LoanService loan) {
        refreshExpiry(loanId, loan);
        return registry.requiredDocumentsFor(loan.loanType(), loan.amount()).stream()
                .map(type -> new DocumentView(type, documents.findByLoanAndType(loanId, type)
                        .map(DocumentService::toFileView).orElse(null)))
                .toList();
    }

    /** Adds the file for one document. A new file replaces the old one, gets a new id and is PENDING. */
    public List<DocumentView> upload(String loanId, LoanService loan, DocumentType type, String originalName,
                                     byte[] content) {
        requireSubmitted(loan);
        if (type == null || !required(loan).contains(type)) {
            throw new IllegalArgumentException("This loan does not need that document.");
        }
        if (content == null || content.length == 0) {
            throw new IllegalArgumentException("This file is empty.");
        }
        if (content.length > MAX_BYTES) {
            throw new IllegalArgumentException("This file is larger than 5 MB.");
        }
        // The name and the content type come from the browser and can be wrong: look at the bytes
        String contentType = sniff(content);
        if (contentType == null) {
            throw new IllegalArgumentException("Choose a PDF, PNG or JPG file.");
        }
        Optional<DocumentEntity> old = documents.findByLoanAndType(loanId, type);
        if (old.isPresent() && old.get().getStatus() == DocumentStatus.VERIFIED) {
            throw new IllegalStateException("This document is already accepted.");
        }

        DocumentEntity fresh = new DocumentEntity(type, cleanName(originalName, type, contentType));
        fresh.setId(UUID.randomUUID().toString());
        fresh.setContentType(contentType);
        fresh.setFileHash(sha256(content));
        fresh.setUploadedAt(clock.instant());

        // The new file goes to the storage first, then the row. If the row fails, the new file is removed.
        storage.save(fresh.getId(), content);
        try {
            documents.replace(loanId, fresh);
        } catch (RuntimeException e) {
            storage.delete(fresh.getId());
            throw e;
        }
        // The old file last. A file left behind is not a problem for the user.
        old.ifPresent(o -> {
            try {
                storage.delete(o.getId());
            } catch (StorageUnavailableException e) {
                log.warn("Could not remove the replaced file {}", o.getId());
            }
        });
        return list(loanId, loan);
    }

    /** The file itself, for the page to open. */
    public StoredFile open(String loanId, String fileId) {
        DocumentEntity row = documents.findFile(loanId, fileId).orElseThrow(DocumentService::fileNotFound);
        byte[] content = storage.read(row.getId()).orElseThrow(DocumentService::fileNotFound);
        return new StoredFile(row.getFileName(), row.getContentType(), content);
    }

    /** An officer accepts a file. An identity card needs an expiry date that is not in the past. */
    public List<DocumentView> accept(String loanId, LoanService loan, String fileId, LocalDate expiryDate, String by) {
        requireSubmitted(loan);
        DocumentEntity row = documents.findFile(loanId, fileId).orElseThrow(DocumentService::fileNotFound);
        requirePending(row);
        if (row.getDocumentType() == DocumentType.IDENTITY_CARD) {
            if (expiryDate == null) {
                throw new IllegalArgumentException("An identity card needs an expiry date.");
            }
            if (expiryDate.isBefore(LocalDate.ofInstant(clock.instant(), ZoneOffset.UTC))) {
                throw new IllegalArgumentException("The expiry date cannot be in the past.");
            }
            row.setExpiryDate(endOfDay(expiryDate));
        } else {
            row.setExpiryDate(null);
        }
        row.setStatus(DocumentStatus.VERIFIED);
        row.setVerifiedBy(by);
        row.setVerifiedAt(clock.instant());
        row.setRejectionReason(null);
        documents.update(row);
        return list(loanId, loan);
    }

    /** An officer rejects a file and says why. The customer reads the reason. */
    public List<DocumentView> reject(String loanId, LoanService loan, String fileId, String reason, String by) {
        requireSubmitted(loan);
        if (reason == null || reason.isBlank()) {
            throw new IllegalArgumentException("A reason is required.");
        }
        if (reason.trim().length() > 500) {
            throw new IllegalArgumentException("The reason has at most 500 characters.");
        }
        DocumentEntity row = documents.findFile(loanId, fileId).orElseThrow(DocumentService::fileNotFound);
        requirePending(row);
        row.setStatus(DocumentStatus.REJECTED);
        row.setRejectionReason(reason.trim());
        row.setVerifiedBy(by);
        row.setVerifiedAt(clock.instant());
        documents.update(row);
        return list(loanId, loan);
    }

    /** The step to DOCUMENTS_CHECKED: every document the loan needs has to be accepted. */
    public void check(String loanId, LoanService loan) {
        refreshExpiry(loanId, loan);
        List<DocumentEntity> rows = documents.findByLoan(loanId);
        List<String> problems = new java.util.ArrayList<>();
        for (DocumentType type : required(loan)) {
            DocumentEntity row = rows.stream().filter(d -> d.getDocumentType() == type).findFirst().orElse(null);
            if (row == null) {
                problems.add(label(type) + " (missing)");
            } else if (row.getStatus() != DocumentStatus.VERIFIED) {
                problems.add(label(type) + " (" + describe(row.getStatus()) + ")");
            }
        }
        if (!problems.isEmpty()) {
            throw new IllegalStateException("These documents are not accepted yet: " + String.join(", ", problems) + ".");
        }
        loan.checkDocuments(checkService, loan.loanType(), rows);
    }

    private static String describe(DocumentStatus status) {
        return switch (status) {
            case PENDING -> "waiting for check";
            case REJECTED -> "rejected";
            case EXPIRED -> "expired";
            case VERIFIED -> "accepted";
        };
    }

    private static void requirePending(DocumentEntity row) {
        if (row.getStatus() != DocumentStatus.PENDING) {
            throw new IllegalStateException("This file was already checked.");
        }
    }

    // ---- helpers ----

    Set<DocumentType> required(LoanService loan) {
        return registry.requiredDocumentsFor(loan.loanType(), loan.amount());
    }

    static void requireSubmitted(LoanService loan) {
        if (loan.loan().status() != LoanStatus.SUBMITTED) {
            throw new IllegalStateException("The documents can only change while the loan is submitted.");
        }
    }

    static ResponseStatusException fileNotFound() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "This file was replaced or does not exist.");
    }

    /** While the loan is SUBMITTED an accepted document whose date has passed is EXPIRED. Later it does not change. */
    void refreshExpiry(String loanId, LoanService loan) {
        if (loan.loan().status() != LoanStatus.SUBMITTED) {
            return;
        }
        Instant now = clock.instant();
        for (DocumentEntity doc : documents.findByLoan(loanId)) {
            if (doc.getStatus() == DocumentStatus.VERIFIED && doc.getExpiryDate() != null
                    && doc.getExpiryDate().isBefore(now)) {
                doc.setStatus(DocumentStatus.EXPIRED);
                documents.update(doc);
            }
        }
    }

    Clock clock() {
        return clock;
    }

    LoanDocumentRepository documents() {
        return documents;
    }

    FileStorage storage() {
        return storage;
    }

    DocumentCheckService checkService() {
        return checkService;
    }

    static DocumentView.FileView toFileView(DocumentEntity d) {
        LocalDate expiry = d.getExpiryDate() == null ? null : LocalDate.ofInstant(d.getExpiryDate(), ZoneOffset.UTC);
        return new DocumentView.FileView(d.getId(), d.getFileName(), d.getStatus(), d.getUploadedAt(), expiry,
                d.getRejectionReason());
    }

    /** The last second of a day in UTC: the document is valid through that day. */
    static Instant endOfDay(LocalDate day) {
        return day.atTime(LocalTime.MAX.withNano(0)).toInstant(ZoneOffset.UTC);
    }

    static String sniff(byte[] b) {
        if (b.length >= 5 && b[0] == '%' && b[1] == 'P' && b[2] == 'D' && b[3] == 'F' && b[4] == '-') {
            return "application/pdf";
        }
        if (b.length >= 8 && (b[0] & 0xFF) == 0x89 && b[1] == 'P' && b[2] == 'N' && b[3] == 'G'
                && b[4] == 0x0D && b[5] == 0x0A && b[6] == 0x1A && b[7] == 0x0A) {
            return "image/png";
        }
        if (b.length >= 3 && (b[0] & 0xFF) == 0xFF && (b[1] & 0xFF) == 0xD8 && (b[2] & 0xFF) == 0xFF) {
            return "image/jpeg";
        }
        return null;
    }

    // Only the last part of the path, no control characters, at most 255 characters
    static String cleanName(String original, DocumentType type, String contentType) {
        String name = original == null ? "" : original.replace('\\', '/');
        name = name.substring(name.lastIndexOf('/') + 1).replaceAll("\\p{Cntrl}", "").trim();
        if (name.isEmpty()) {
            String ext = switch (contentType) {
                case "application/pdf" -> ".pdf";
                case "image/png" -> ".png";
                default -> ".jpg";
            };
            name = type.name().toLowerCase() + ext;
        }
        return name.length() > 255 ? name.substring(name.length() - 255) : name;
    }

    private static String sha256(byte[] content) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(content));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    static String label(DocumentType type) {
        String text = type.name().toLowerCase().replace('_', ' ');
        return Character.toUpperCase(text.charAt(0)) + text.substring(1);
    }

    static byte[] bytes(String text) {
        return text.getBytes(StandardCharsets.UTF_8);
    }
}
