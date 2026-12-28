package com.loanworkflow.storage;

/** The storage did not answer. The user can try again later. */
public class StorageUnavailableException extends RuntimeException {

    public StorageUnavailableException(Throwable cause) {
        super("The file storage is not available now. Try again in a few minutes.", cause);
    }
}
