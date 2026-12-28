package com.loanworkflow.document;

/** A file with what is needed to send it back to the browser. */
public record StoredFile(String name, String contentType, byte[] content) {
}
