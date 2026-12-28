package com.loanworkflow.storage;

import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/** Keeps the files in memory. Used in tests, so they do not need Azurite. */
public class InMemoryFileStorage implements FileStorage {

    private final Map<String, byte[]> files = new ConcurrentHashMap<>();

    @Override
    public void save(String name, byte[] content) {
        files.put(name, content.clone());
    }

    @Override
    public Optional<byte[]> read(String name) {
        return Optional.ofNullable(files.get(name)).map(byte[]::clone);
    }

    @Override
    public void delete(String name) {
        files.remove(name);
    }

    public int count() {
        return files.size();
    }
}
