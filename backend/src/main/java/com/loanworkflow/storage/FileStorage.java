package com.loanworkflow.storage;

import java.util.Optional;

/** Where the files of the documents are kept. The database only has the row about the file. */
public interface FileStorage {

    /** Keeps the content under this name. A name is the id of the file, never the name the user gave. */
    void save(String name, byte[] content);

    /** The content, or empty when there is nothing under this name. */
    Optional<byte[]> read(String name);

    /** Removes the file. A name that is not there is not an error. */
    void delete(String name);
}
