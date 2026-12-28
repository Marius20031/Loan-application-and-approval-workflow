package com.loanworkflow.storage;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class InMemoryFileStorageTest {

    private final InMemoryFileStorage storage = new InMemoryFileStorage();

    @Test
    void savesAndReadsAFile() {
        storage.save("a", new byte[] {1, 2, 3});

        assertArrayEquals(new byte[] {1, 2, 3}, storage.read("a").orElseThrow());
    }

    @Test
    void aMissingFileIsEmpty() {
        assertTrue(storage.read("nope").isEmpty());
    }

    @Test
    void deletesAFileAndIgnoresAMissingOne() {
        storage.save("a", new byte[] {1});

        storage.delete("a");
        storage.delete("a");

        assertEquals(0, storage.count());
    }

    @Test
    void changingTheArrayAfterSavingDoesNotChangeTheFile() {
        byte[] content = {1, 2};
        storage.save("a", content);
        content[0] = 9;

        assertEquals(1, storage.read("a").orElseThrow()[0]);
    }
}
