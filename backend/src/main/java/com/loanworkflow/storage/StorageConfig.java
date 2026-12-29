package com.loanworkflow.storage;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class StorageConfig {

    /**
     * The default connection string is Azurite, the storage emulator. A real connection string is a
     * secret: it comes from the environment and is never put in the repository.
     */
    @Bean
    @ConditionalOnMissingBean(FileStorage.class)
    public FileStorage fileStorage(
            @Value("${app.storage.connection-string}") String connectionString,
            @Value("${app.storage.container:loan-documents}") String container) {
        return new AzureBlobFileStorage(connectionString, container);
    }
}
