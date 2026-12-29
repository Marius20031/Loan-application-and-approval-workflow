package com.loanworkflow.loan;

import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.server.ResponseStatusException;

import com.loanworkflow.approval.ApprovalException;
import com.loanworkflow.document.IncompleteDocumentsException;
import com.loanworkflow.storage.StorageUnavailableException;

/** Turns domain errors into HTTP answers with a short message. */
@RestControllerAdvice
public class ApiExceptionHandler {

    // Bad input: missing fields, negative numbers, unknown method names
    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Map<String, String>> badRequest(IllegalArgumentException e) {
        return error(HttpStatus.BAD_REQUEST, e);
    }

    // Not found and similar answers keep their status and send their text as {"error": "..."}
    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<Map<String, String>> withStatus(ResponseStatusException e) {
        return ResponseEntity.status(e.getStatusCode()).body(Map.of("error", String.valueOf(e.getReason())));
    }

    // The body is missing or is not what the endpoint expects, for example 1.5 where a whole number is needed
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<Map<String, String>> unreadable(HttpMessageNotReadableException e) {
        return ResponseEntity.badRequest().body(Map.of("error", "The request body is missing or wrong."));
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ResponseEntity<Map<String, String>> tooLarge(MaxUploadSizeExceededException e) {
        return ResponseEntity.badRequest().body(Map.of("error", "This file is larger than 5 MB."));
    }

    // The file storage does not answer: the user can try again later
    @ExceptionHandler(StorageUnavailableException.class)
    public ResponseEntity<Map<String, String>> storageDown(StorageUnavailableException e) {
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(Map.of("error", e.getMessage()));
    }

    // The request is fine, but the loan is not in a state that allows it
    @ExceptionHandler({InvalidTransitionException.class, ApprovalException.class, IllegalStateException.class,
            IncompleteDocumentsException.class})
    public ResponseEntity<Map<String, String>> conflict(RuntimeException e) {
        return error(HttpStatus.CONFLICT, e);
    }

    private static ResponseEntity<Map<String, String>> error(HttpStatus status, RuntimeException e) {
        return ResponseEntity.status(status).body(Map.of("error", String.valueOf(e.getMessage())));
    }
}
