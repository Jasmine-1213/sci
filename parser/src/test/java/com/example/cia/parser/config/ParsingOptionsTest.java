package com.example.cia.parser.config;

import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;

/**
 * Tests validation logic for {@link ParsingOptions}.
 */
public class ParsingOptionsTest {

    /**
     * Ensures validate throws when version identifier is missing.
     *
     * @throws IOException thrown when temp directories fail
     */
    @Test
    public void validateShouldThrowWhenVersionMissing() throws IOException {
        final Path sourceRoot = Files.createTempDirectory("parser-src");
        final ParsingOptions options = ParsingOptions.builder()
            .sourceRoot(sourceRoot)
            .resourcesRoot(sourceRoot)
            .build();
        assertThrows(IllegalArgumentException.class, options::validate);
    }
}
