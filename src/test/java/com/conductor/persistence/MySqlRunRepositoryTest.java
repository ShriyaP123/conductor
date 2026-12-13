package com.conductor.persistence;

import static org.junit.jupiter.api.Assumptions.assumeTrue;

import org.junit.jupiter.api.BeforeEach;

/**
 * The same contract, against a real MySQL. It uses its own database (conductor_test), so your run history is untouched.
 * It is skipped when MySQL is not running, so "mvn test" works on any machine. To run it:
 *   start MySQL 8, then   mvn test
 * Settings (optional): CONDUCTOR_TEST_DB_URL, CONDUCTOR_TEST_DB_USER, CONDUCTOR_TEST_DB_PASSWORD.
 */
class MySqlRunRepositoryTest extends RunRepositoryContract {
    private RunRepository repo;

    @BeforeEach
    void connect() {
        String url = env("CONDUCTOR_TEST_DB_URL", "jdbc:mysql://localhost:3306/conductor_test"
                + "?createDatabaseIfNotExist=true&useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=UTC");
        String user = env("CONDUCTOR_TEST_DB_USER", "root");
        String password = env("CONDUCTOR_TEST_DB_PASSWORD", env("CONDUCTOR_DB_PASSWORD", "root"));
        try {
            repo = new MySqlRunRepository(url, user, password);
        } catch (RuntimeException e) {
            repo = null;
        }
        assumeTrue(repo != null, "MySQL is not reachable, skipping MySQL repository tests");
    }

    @Override
    protected RunRepository repo() { return repo; }

    private static String env(String name, String fallback) {
        String v = System.getenv(name);
        return v == null || v.isBlank() ? fallback : v;
    }
}
