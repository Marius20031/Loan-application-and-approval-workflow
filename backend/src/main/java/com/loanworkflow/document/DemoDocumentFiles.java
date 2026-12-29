package com.loanworkflow.document;

import java.nio.charset.StandardCharsets;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import com.loanworkflow.persistence.entity.DocumentEntity;
import com.loanworkflow.persistence.repository.DocumentRepository;
import com.loanworkflow.storage.FileStorage;

/**
 * The sample documents of the demo data have a row but no file. This puts a small PDF in the storage
 * for each one, so they can be opened. When the storage does not run, it only logs a warning.
 */
@Component
@Order(2)
public class DemoDocumentFiles implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(DemoDocumentFiles.class);

    private static final byte[] SAMPLE_PDF = ("%PDF-1.4\n1 0 obj<</Type/Catalog/Pages 2 0 R>>endobj\n"
            + "2 0 obj<</Type/Pages/Kids[3 0 R]/Count 1>>endobj\n"
            + "3 0 obj<</Type/Page/Parent 2 0 R/MediaBox[0 0 200 100]>>endobj\n"
            + "trailer<</Root 1 0 R>>\n%%EOF\n").getBytes(StandardCharsets.US_ASCII);

    private final DocumentRepository documents;
    private final FileStorage storage;
    private final boolean enabled;

    public DemoDocumentFiles(DocumentRepository documents, FileStorage storage,
                             @Value("${app.seed-data.enabled:true}") boolean enabled) {
        this.documents = documents;
        this.storage = storage;
        this.enabled = enabled;
    }

    @Override
    public void run(String... args) {
        if (!enabled) {
            return;
        }
        List<DocumentEntity> rows = documents.findAll().stream().filter(d -> d.getContentType() == null).toList();
        try {
            for (DocumentEntity row : rows) {
                storage.save(row.getId(), SAMPLE_PDF);
                row.setContentType("application/pdf");
                documents.save(row);
            }
        } catch (RuntimeException e) {
            log.warn("The demo documents have no file: the file storage does not run (docker compose up -d).");
        }
    }
}
