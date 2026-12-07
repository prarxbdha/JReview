package com.prarxbdha.jreview;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** Drives the menu with typed input, using fakes instead of Ollama and MySQL. */
class ReviewCliTest {

    /** Fake moderation: anything containing "link" is SPAM, "idiot" is TOXIC, "fail" breaks. */
    private final ModerationService service = new ModerationService(null) {
        @Override
        public Verdict moderate(String review) {
            if (review.contains("fail")) {
                throw new IllegalStateException("Ollama is unavailable");
            }
            if (review.contains("link")) {
                return Verdict.SPAM;
            }
            if (review.contains("idiot")) {
                return Verdict.TOXIC;
            }
            return Verdict.VERIFIED;
        }
    };

    /** Fake database: keeps rows in a Java list instead of MySQL. */
    private final List<SavedReview> rows = new ArrayList<>();
    private final ReviewRepository repository = new ReviewRepository("unused", "unused", "unused") {
        @Override
        public void save(String text, Verdict verdict) {
            rows.add(new SavedReview(rows.size() + 1, text, verdict, LocalDateTime.of(2026, 1, 1, 12, 0)));
        }

        @Override
        public List<SavedReview> findAll() {
            return rows;
        }

        @Override
        public Map<Verdict, Integer> countByVerdict() {
            Map<Verdict, Integer> counts = new EnumMap<>(Verdict.class);
            for (Verdict verdict : Verdict.values()) {
                counts.put(verdict, 0);
            }
            for (SavedReview row : rows) {
                counts.put(row.verdict(), counts.get(row.verdict()) + 1);
            }
            return counts;
        }
    };

    @Test
    void customInputShowsTheVerdictAndSavesIt() {
        String output = run("1\nBroke after two days.\n0\n");

        assertTrue(output.contains("Review:  Broke after two days."));
        assertTrue(output.contains("Verdict: VERIFIED"));
        assertTrue(output.contains("Saved to MySQL."));
        assertTrue(output.contains("Goodbye!"));
        assertEquals(1, rows.size());
        assertEquals(Verdict.VERIFIED, rows.get(0).verdict());
    }

    @Test
    void jsonInputShowsResultsAndSavesAll() {
        String output = run("2\n[{\"text\":\"Great product\"},{\"text\":\"Click my link!\"}]\n\n0\n");

        assertTrue(output.contains("Summary: 2 review(s) — VERIFIED 1, SPAM 1, TOXIC 0"));
        assertTrue(output.contains("Saved 2 review(s) to MySQL."));
        assertEquals(2, rows.size());
    }

    @Test
    void showSavedListsRowsAndTotals() {
        String output = run("1\nGreat product\n1\nYou idiot\n3\n0\n");

        assertTrue(output.contains("ID    VERDICT"));
        assertTrue(output.contains("Great product"));
        assertTrue(output.contains("Totals in MySQL: VERIFIED 1, SPAM 0, TOXIC 1"));
    }

    @Test
    void showSavedWithEmptyTableSaysSo() {
        assertTrue(run("3\n0\n").contains("No reviews saved yet."));
    }

    @Test
    void blankCustomInputShowsAFriendlyError() {
        assertTrue(run("1\n   \n0\n").contains("Error: Review text must not be blank."));
    }

    @Test
    void invalidJsonShowsAFriendlyError() {
        assertTrue(run("2\n{bad\n\n0\n").contains("Error: That is not valid JSON."));
    }

    @Test
    void ollamaFailureShowsAFriendlyErrorAndSavesNothing() {
        String output = run("1\nThis will fail\n0\n");

        assertTrue(output.contains("Ollama is unavailable."));
        assertTrue(rows.isEmpty());
    }

    @Test
    void databaseFailureShowsAFriendlyError() {
        ReviewRepository broken = new ReviewRepository("unused", "unused", "unused") {
            @Override
            public void save(String text, Verdict verdict) throws SQLException {
                throw new SQLException("Communications link failure");
            }
        };

        String output = run("1\nGreat product\n0\n", broken);

        assertTrue(output.contains("Verdict: VERIFIED"));
        assertTrue(output.contains("Database error: Communications link failure"));
    }

    private String run(String input) {
        return run(input, repository);
    }

    private String run(String input, ReviewRepository repo) {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        PrintStream out = new PrintStream(bytes, true, StandardCharsets.UTF_8);
        BufferedReader in = new BufferedReader(new StringReader(input));
        new ReviewCli(service, new ReviewInputParser(), repo, in, out).run();
        return bytes.toString(StandardCharsets.UTF_8);
    }
}
