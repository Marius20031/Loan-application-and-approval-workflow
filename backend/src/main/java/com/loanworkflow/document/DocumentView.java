package com.loanworkflow.document;

import java.time.Instant;
import java.time.LocalDate;

/** One document a loan needs, with the file the customer added for it, or null. */
public record DocumentView(DocumentType type, FileView file) {

    public record FileView(
            String id,
            String name,
            DocumentStatus status,
            Instant uploadedAt,
            LocalDate expiryDate,
            String rejectionReason) {
    }
}
