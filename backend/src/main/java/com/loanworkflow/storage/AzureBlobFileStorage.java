package com.loanworkflow.storage;

import java.util.Optional;

import com.azure.core.util.BinaryData;
import com.azure.storage.blob.BlobClient;
import com.azure.storage.blob.BlobContainerClient;
import com.azure.storage.blob.BlobServiceClientBuilder;
import com.azure.storage.blob.models.BlobStorageException;

/**
 * Keeps the files in an Azure Blob Storage container. The container is private: a file is only
 * reachable through the backend, which checks who is asking. On a computer the same API is
 * served by Azurite.
 */
public class AzureBlobFileStorage implements FileStorage {

    private final BlobContainerClient container;
    private volatile boolean containerReady;

    public AzureBlobFileStorage(String connectionString, String containerName) {
        this.container = new BlobServiceClientBuilder()
                .connectionString(connectionString)
                .buildClient()
                .getBlobContainerClient(containerName);
    }

    @Override
    public void save(String name, byte[] content) {
        try {
            ensureContainer();
            container.getBlobClient(name).upload(BinaryData.fromBytes(content), true);
        } catch (RuntimeException e) {
            throw new StorageUnavailableException(e);
        }
    }

    @Override
    public Optional<byte[]> read(String name) {
        try {
            ensureContainer();
            BlobClient blob = container.getBlobClient(name);
            return blob.exists() ? Optional.of(blob.downloadContent().toBytes()) : Optional.empty();
        } catch (RuntimeException e) {
            throw new StorageUnavailableException(e);
        }
    }

    @Override
    public void delete(String name) {
        try {
            ensureContainer();
            container.getBlobClient(name).deleteIfExists();
        } catch (RuntimeException e) {
            throw new StorageUnavailableException(e);
        }
    }

    // The application starts without the storage: the container is created at the first use
    private void ensureContainer() {
        if (containerReady) {
            return;
        }
        try {
            container.createIfNotExists();
        } catch (BlobStorageException e) {
            if (e.getStatusCode() != 409) {
                throw e;
            }
        }
        containerReady = true;
    }
}
