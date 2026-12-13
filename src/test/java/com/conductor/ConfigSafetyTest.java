package com.conductor;

import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

/**
 * Guards against pushing a secret to GitHub by accident: the files that ARE committed must hold no real
 * keys or passwords, and the file that does hold them must be ignored by Git.
 */
class ConfigSafetyTest {
    private static final Pattern API_KEY = Pattern.compile("sk-[A-Za-z0-9_-]{8,}");
    private static final List<Path> COMMITTED = List.of(
            Path.of("src/main/resources/application.properties"),
            Path.of("secrets.properties.example"));

    @Test
    void committedConfigFilesContainNoApiKeys() throws IOException {
        for (Path file : COMMITTED) {
            String text = Files.readString(file);
            assertFalse(API_KEY.matcher(text).find(), file + " contains something that looks like an API key");
        }
    }

    @Test
    void committedConfigFilesHaveNoHardcodedPasswordOrKey() throws IOException {
        for (Path file : COMMITTED) {
            for (String line : Files.readAllLines(file)) {
                String t = line.trim();
                if (t.startsWith("#") || !t.contains("=")) continue;
                String key = t.substring(0, t.indexOf('=')).trim();
                String value = t.substring(t.indexOf('=') + 1).trim();
                boolean secret = key.endsWith("password") || key.endsWith("api-key");
                if (!secret || value.isEmpty()) continue;
                // the only allowed value is a reference to an environment variable with an EMPTY default
                assertTrue(value.matches("\\$\\{[A-Z_]+:}"), file + ": '" + key + "' must be empty or an env reference, not a real value");
            }
        }
    }

    @Test
    void secretsFileIsIgnoredByGit() throws IOException {
        String ignore = Files.readString(Path.of(".gitignore"));
        assertTrue(ignore.lines().anyMatch(l -> l.trim().equals("secrets.properties")), "secrets.properties must be listed in .gitignore");
        assertTrue(ignore.lines().anyMatch(l -> l.trim().equals(".env")), ".env must be listed in .gitignore");
    }

    @Test
    void applicationPropertiesLoadsTheLocalSecretsFile() throws IOException {
        String props = Files.readString(Path.of("src/main/resources/application.properties"));
        assertTrue(props.contains("spring.config.import=optional:file:./secrets.properties"));
    }
}
