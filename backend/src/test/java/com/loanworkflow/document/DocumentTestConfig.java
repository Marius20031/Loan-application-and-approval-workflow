package com.loanworkflow.document;

import java.time.Clock;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;

import com.loanworkflow.storage.FileStorage;
import com.loanworkflow.storage.InMemoryFileStorage;

/** What the web tests need to work with documents: everything is kept in memory, so no database and no Azurite. */
@Configuration
@Import({InMemoryLoanDocumentRepository.class, DocumentService.class, DocumentCheckService.class,
        DocumentRequirementRegistry.class, PersonalLoanDocumentStrategy.class, AutoLoanDocumentStrategy.class,
        MortgageDocumentStrategy.class, BusinessLoanDocumentStrategy.class})
public class DocumentTestConfig {

    @Bean
    FileStorage fileStorage() {
        return new InMemoryFileStorage();
    }

    @Bean
    Clock clock() {
        return Clock.systemUTC();
    }
}
