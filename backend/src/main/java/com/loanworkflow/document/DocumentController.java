package com.loanworkflow.document;

import java.nio.charset.StandardCharsets;
import java.util.List;

import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import com.loanworkflow.loan.LoanRepository;
import com.loanworkflow.loan.LoanService;

@RestController
public class DocumentController {

    public record AcceptRequest(java.time.LocalDate expiryDate) {
    }

    public record RejectFileRequest(String reason) {
    }

    private final LoanRepository loans;
    private final DocumentService documents;

    public DocumentController(LoanRepository loans, DocumentService documents) {
        this.loans = loans;
        this.documents = documents;
    }

    // The documents the loan needs, with the file for each one
    @GetMapping("/loans/{id}/files")
    public List<DocumentView> list(@PathVariable String id, Authentication who) {
        return documents.list(id, findFor(id, who));
    }

    // The customer adds one file. PDF, PNG or JPG, up to 5 MB.
    @PostMapping("/loans/{id}/files")
    public List<DocumentView> upload(@PathVariable String id,
                                     @RequestParam DocumentType type,
                                     @RequestParam("file") MultipartFile file,
                                     Authentication who) throws java.io.IOException {
        return documents.upload(id, findFor(id, who), type, file.getOriginalFilename(), file.getBytes());
    }

    // An officer accepts the file. An identity card needs an expiry date.
    @PostMapping("/loans/{id}/files/{fileId}/accept")
    public List<DocumentView> accept(@PathVariable String id, @PathVariable String fileId,
                                     @RequestBody AcceptRequest request, Authentication who) {
        return documents.accept(id, findFor(id, who), fileId, request.expiryDate(), who.getName());
    }

    // An officer rejects the file and says why
    @PostMapping("/loans/{id}/files/{fileId}/reject")
    public List<DocumentView> reject(@PathVariable String id, @PathVariable String fileId,
                                     @RequestBody RejectFileRequest request, Authentication who) {
        return documents.reject(id, findFor(id, who), fileId, request.reason(), who.getName());
    }

    // The file itself, so the page can open it in a new tab
    @GetMapping("/loans/{id}/files/{fileId}")
    public ResponseEntity<byte[]> open(@PathVariable String id, @PathVariable String fileId, Authentication who) {
        findFor(id, who);
        StoredFile file = documents.open(id, fileId);
        return ResponseEntity.ok()
                // What the first bytes said, never the type the browser gave: an HTML page named id.pdf cannot run here
                .contentType(MediaType.parseMediaType(file.contentType()))
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.inline().filename(file.name(), StandardCharsets.UTF_8).build().toString())
                .header("X-Content-Type-Options", "nosniff")
                .body(file.content());
    }

    /** Like the loan endpoints: an applicant gets "not found" for somebody else's loan. */
    private LoanService findFor(String id, Authentication who) {
        LoanService loan = loans.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "loan not found"));
        boolean applicant = who.getAuthorities().stream().anyMatch(a -> a.getAuthority().equals("ROLE_APPLICANT"));
        if (applicant && !who.getName().equals(loan.applicant().name())) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "loan not found");
        }
        return loan;
    }
}
