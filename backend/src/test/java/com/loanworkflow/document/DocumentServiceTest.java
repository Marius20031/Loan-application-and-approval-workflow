package com.loanworkflow.document;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.loanworkflow.approval.Role;
import com.loanworkflow.approval.User;
import com.loanworkflow.loan.LoanService;
import com.loanworkflow.loan.LoanType;
import com.loanworkflow.scoring.RuleBasedScoringStrategy;
import com.loanworkflow.storage.FileStorage;
import com.loanworkflow.storage.InMemoryFileStorage;
import com.loanworkflow.storage.StorageUnavailableException;

class DocumentServiceTest {

    private final InMemoryFileStorage storage = new InMemoryFileStorage();
    private final InMemoryLoanDocumentRepository rows = new InMemoryLoanDocumentRepository();

    private DocumentService service(FileStorage fileStorage, Clock clock) {
        DocumentRequirementRegistry registry = new DocumentRequirementRegistry(List.of(
                new PersonalLoanDocumentStrategy(), new AutoLoanDocumentStrategy(),
                new MortgageDocumentStrategy(), new BusinessLoanDocumentStrategy()));
        return new DocumentService(rows, fileStorage, registry, new DocumentCheckService(registry, clock), clock);
    }

    private LoanService loan(Clock clock) {
        LoanService loan = new LoanService(new User("amy", Role.APPLICANT), new BigDecimal("1000"),
                new RuleBasedScoringStrategy(), clock);
        loan.setId("L1");
        loan.setLoanType(LoanType.PERSONAL);
        return loan;
    }

    private static Clock at(String instant) {
        return Clock.fixed(Instant.parse(instant), ZoneOffset.UTC);
    }

    @Test
    void anAcceptedDocumentWhoseDatePassedBecomesExpiredWhileTheLoanIsSubmitted() {
        Clock day1 = at("2027-01-01T10:00:00Z");
        DocumentService early = service(storage, day1);
        LoanService loan = loan(day1);
        String id = early.upload("L1", loan, DocumentType.IDENTITY_CARD, "a.pdf", DocumentsFixture.PDF).stream()
                .filter(d -> d.type() == DocumentType.IDENTITY_CARD).findFirst().orElseThrow().file().id();
        early.accept("L1", loan, id, LocalDate.parse("2027-01-05"), "olga");

        // the last second of the day is still valid, the next one is not
        DocumentService lastSecond = service(storage, at("2027-01-05T23:59:59Z"));
        assertEquals(DocumentStatus.VERIFIED, status(lastSecond.list("L1", loan)));
        DocumentService later = service(storage, at("2027-01-06T00:00:00Z"));
        assertEquals(DocumentStatus.EXPIRED, status(later.list("L1", loan)));
    }

    private static DocumentStatus status(List<DocumentView> views) {
        return views.stream().filter(v -> v.type() == DocumentType.IDENTITY_CARD).findFirst().orElseThrow()
                .file().status();
    }

    @Test
    void anExpiredDocumentBlocksTheStep() {
        Clock day1 = at("2027-01-01T10:00:00Z");
        DocumentService early = service(storage, day1);
        LoanService loan = loan(day1);
        for (DocumentType type : List.of(DocumentType.IDENTITY_CARD, DocumentType.PROOF_OF_INCOME)) {
            String id = early.upload("L1", loan, type, "a.pdf", DocumentsFixture.PDF).stream()
                    .filter(d -> d.type() == type).findFirst().orElseThrow().file().id();
            early.accept("L1", loan, id, type == DocumentType.IDENTITY_CARD ? LocalDate.parse("2027-01-05") : null, "olga");
        }

        IllegalStateException e = assertThrows(IllegalStateException.class,
                () -> service(storage, at("2027-02-01T10:00:00Z")).check("L1", loan));
        assertTrue(e.getMessage().contains("Identity card (expired)"));
    }

    @Test
    void whenTheRowFailsTheNewFileIsRemovedFromTheStorage() {
        LoanDocumentRepository failing = new InMemoryLoanDocumentRepository() {
            @Override
            public com.loanworkflow.persistence.entity.DocumentEntity replace(String loanId,
                    com.loanworkflow.persistence.entity.DocumentEntity fresh) {
                throw new IllegalStateException("database down");
            }
        };
        DocumentRequirementRegistry registry = new DocumentRequirementRegistry(List.of(new PersonalLoanDocumentStrategy()));
        Clock clock = at("2027-01-01T10:00:00Z");
        DocumentService broken = new DocumentService(failing, storage, registry,
                new DocumentCheckService(registry, clock), clock);

        assertThrows(IllegalStateException.class,
                () -> broken.upload("L1", loan(clock), DocumentType.IDENTITY_CARD, "a.pdf", DocumentsFixture.PDF));

        assertEquals(0, storage.count());
    }

    @Test
    void theOldFileIsRemovedAfterAReplace() {
        Clock clock = at("2027-01-01T10:00:00Z");
        DocumentService service = service(storage, clock);
        LoanService loan = loan(clock);
        service.upload("L1", loan, DocumentType.IDENTITY_CARD, "a.pdf", DocumentsFixture.PDF);
        service.upload("L1", loan, DocumentType.IDENTITY_CARD, "b.pdf", DocumentsFixture.PDF);

        assertEquals(1, storage.count());
    }

    @Test
    void whenTheStorageDoesNotAnswerNothingIsSaved() {
        FileStorage down = new FileStorage() {
            public void save(String name, byte[] content) {
                throw new StorageUnavailableException(new RuntimeException("no azurite"));
            }

            public java.util.Optional<byte[]> read(String name) {
                return java.util.Optional.empty();
            }

            public void delete(String name) {
            }
        };
        Clock clock = at("2027-01-01T10:00:00Z");

        assertThrows(StorageUnavailableException.class, () -> service(down, clock)
                .upload("L1", loan(clock), DocumentType.IDENTITY_CARD, "a.pdf", DocumentsFixture.PDF));
        assertNull(rows.findByLoanAndType("L1", DocumentType.IDENTITY_CARD).orElse(null));
    }

    @Test
    void theEndOfTheDayIsTheLastSecondInUtc() {
        assertEquals(Instant.parse("2027-01-05T23:59:59Z"), DocumentService.endOfDay(LocalDate.parse("2027-01-05")));
    }

    @Test
    void aNameWithoutALettersGetsADefault() {
        assertEquals("identity_card.png", DocumentService.cleanName("  ", DocumentType.IDENTITY_CARD, "image/png"));
        assertEquals("a.pdf", DocumentService.cleanName("C:\\\\x\\\\a.pdf", DocumentType.OTHER, "application/pdf"));
    }
}
