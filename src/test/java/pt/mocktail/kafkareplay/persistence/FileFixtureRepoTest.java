package pt.mocktail.kafkareplay.persistence;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import pt.mocktail.kafkareplay.persistence.exception.FileDBInitException;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

class FileFixtureRepoTest {

    @Test
    void rejectsAFixtureStillUsingMappings(@TempDir Path folder) throws IOException {
        Files.writeString(folder.resolve("old.json"),
            "{\"origin\": \"a\", \"destination\": \"b\", \"mappings\": [], \"response\": \"{tag}\"}");

        var error = Assertions.assertThrows(FileDBInitException.class, () -> new FileFixtureRepo(folder.toString()));

        Assertions.assertTrue(error.getMessage().contains("old.json"), error.getMessage());
    }
}
