package com.prarxbdha.jreview;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.sql.SQLException;
import java.util.Properties;

/**
 * Starts the app. Everything is created here by hand with "new", so you can
 * see exactly which object uses which:
 *
 *   ReviewCli -> ModerationService -> OllamaClient
 *             -> ReviewRepository  -> MySQL
 *             -> ReviewInputParser
 */
public class Main {

    public static void main(String[] args) throws IOException {
        Properties config = loadConfig();

        OllamaClient ollama = new OllamaClient(
                setting(config, "ollama.url"),
                setting(config, "ollama.model"));
        ModerationService service = new ModerationService(ollama);

        ReviewRepository repository = new ReviewRepository(
                setting(config, "db.url"),
                setting(config, "db.user"),
                setting(config, "db.password"));

        try {
            repository.createTableIfMissing();
        } catch (SQLException e) {
            System.out.println("Cannot connect to MySQL: " + e.getMessage());
            System.out.println("Check that MySQL is running and that db.user / db.password are correct.");
            return;
        }

        BufferedReader in = new BufferedReader(new InputStreamReader(System.in));
        new ReviewCli(service, new ReviewInputParser(), repository, in, System.out).run();
    }

    /** Reads src/main/resources/config.properties. */
    private static Properties loadConfig() throws IOException {
        Properties config = new Properties();
        try (InputStream file = Main.class.getResourceAsStream("/config.properties")) {
            if (file != null) {
                config.load(file);
            }
        }
        return config;
    }

    /** An environment variable wins over the file: db.password -> DB_PASSWORD. */
    private static String setting(Properties config, String key) {
        String fromEnvironment = System.getenv(key.toUpperCase().replace('.', '_'));
        if (fromEnvironment != null) {
            return fromEnvironment;
        }
        return config.getProperty(key, "");
    }
}
