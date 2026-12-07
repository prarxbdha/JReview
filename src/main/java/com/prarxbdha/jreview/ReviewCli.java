package com.prarxbdha.jreview;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.PrintStream;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * The whole user interface: a terminal menu. It owns no moderation logic
 * (that is ModerationService) and no SQL (that is ReviewRepository).
 */
public class ReviewCli {

    private final ModerationService service;
    private final ReviewInputParser parser;
    private final ReviewRepository repository;
    private final BufferedReader in;
    private final PrintStream out;

    public ReviewCli(ModerationService service, ReviewInputParser parser,
                     ReviewRepository repository, BufferedReader in, PrintStream out) {
        this.service = service;
        this.parser = parser;
        this.repository = repository;
        this.in = in;
        this.out = out;
    }

    public void run() {
        out.println("JReview — classify e-commerce reviews");
        out.println("Rules: TOXIC first, SPAM second, VERIFIED otherwise.");
        out.println("A negative but genuine review is still VERIFIED.");

        while (true) {
            out.println();
            out.println("1) Custom input");
            out.println("2) JSON multiple inputs");
            out.println("3) Show saved reviews");
            out.println("0) Exit");
            out.print("Choose an option: ");
            out.flush();

            String choice = readLine();
            if (choice == null) {
                out.println("Goodbye!");
                return;
            }

            switch (choice.trim().toLowerCase()) {
                case "1" -> classifyOne();
                case "2" -> classifyMany();
                case "3" -> showSaved();
                case "0", "q", "quit", "exit" -> {
                    out.println("Goodbye!");
                    return;
                }
                default -> out.println("Please enter 1, 2, 3, or 0.");
            }
        }
    }

    /** Mode 1: one review typed at the prompt. */
    private void classifyOne() {
        out.println();
        out.print("Review text: ");
        out.flush();
        String line = readLine();
        if (line == null) {
            return;
        }

        try {
            String review = parser.extract(line);
            Verdict verdict = service.moderate(review);
            out.println();
            out.println("Review:  " + review);
            out.println("Verdict: " + verdict + " — " + meaning(verdict));

            repository.save(review, verdict);
            out.println("Saved to MySQL.");
        } catch (IllegalStateException e) {
            reportOllamaUnavailable();
        } catch (IllegalArgumentException e) {
            out.println("Error: " + e.getMessage());
        } catch (SQLException e) {
            reportDatabaseError(e);
        }
    }

    /** Mode 2: a JSON array of {"text": ...} objects, one per review. */
    private void classifyMany() {
        out.println();
        out.println("Paste a JSON array of objects with a text field, for example:");
        out.println("[{\"text\":\"Great product\"},{\"text\":\"Click my link!\"}]");
        out.println("Finish with an empty line.");

        StringBuilder buffer = new StringBuilder();
        while (true) {
            String line = readLine();
            if (line == null) {
                return;
            }
            if (line.isBlank()) {
                break;
            }
            buffer.append(line).append('\n');
        }

        try {
            List<String> reviews = parser.extractMany(buffer.toString());

            List<Verdict> verdicts = new ArrayList<>();
            for (String review : reviews) {
                verdicts.add(service.moderate(review));
            }
            printResults(reviews, verdicts);

            for (int i = 0; i < reviews.size(); i++) {
                repository.save(reviews.get(i), verdicts.get(i));
            }
            out.println("Saved " + reviews.size() + " review(s) to MySQL.");
        } catch (IllegalStateException e) {
            reportOllamaUnavailable();
        } catch (IllegalArgumentException e) {
            out.println("Error: " + e.getMessage());
        } catch (SQLException e) {
            reportDatabaseError(e);
        }
    }

    /** Option 3: read everything back from MySQL. */
    private void showSaved() {
        try {
            List<SavedReview> saved = repository.findAll();
            out.println();
            if (saved.isEmpty()) {
                out.println("No reviews saved yet.");
                return;
            }

            out.printf("%-5s %-10s %-19s %s%n", "ID", "VERDICT", "SAVED AT", "REVIEW");
            for (SavedReview row : saved) {
                out.printf("%-5d %-10s %-19s %s%n", row.id(), row.verdict(),
                        row.createdAt().toString().replace('T', ' '), shorten(row.text(), 50));
            }

            Map<Verdict, Integer> counts = repository.countByVerdict();
            out.println();
            out.printf("Totals in MySQL: VERIFIED %d, SPAM %d, TOXIC %d%n",
                    counts.get(Verdict.VERIFIED), counts.get(Verdict.SPAM), counts.get(Verdict.TOXIC));
        } catch (SQLException e) {
            reportDatabaseError(e);
        }
    }

    private void printResults(List<String> reviews, List<Verdict> verdicts) {
        int verified = 0, spam = 0, toxic = 0;

        out.println();
        out.printf("%-4s %-10s %s%n", "#", "VERDICT", "REVIEW");
        for (int i = 0; i < reviews.size(); i++) {
            Verdict verdict = verdicts.get(i);
            out.printf("%-4d %-10s %s%n", i + 1, verdict, shorten(reviews.get(i), 60));
            switch (verdict) {
                case VERIFIED -> verified++;
                case SPAM -> spam++;
                case TOXIC -> toxic++;
            }
        }

        out.println();
        out.printf("Summary: %d review(s) — VERIFIED %d, SPAM %d, TOXIC %d%n",
                verdicts.size(), verified, spam, toxic);
    }

    private String shorten(String text, int max) {
        return text.length() <= max ? text : text.substring(0, max - 1) + "…";
    }

    private String meaning(Verdict verdict) {
        return switch (verdict) {
            case VERIFIED -> "genuine first-hand opinion (positive or negative)";
            case SPAM -> "promotion, affiliate link, giveaway, phishing, or fake content";
            case TOXIC -> "harassment, hate, threats, or personal abuse";
        };
    }

    private void reportOllamaUnavailable() {
        out.println("Ollama is unavailable. Is 'ollama serve' running with the model pulled?");
    }

    private void reportDatabaseError(SQLException e) {
        out.println("Database error: " + e.getMessage());
    }

    private String readLine() {
        try {
            return in.readLine();
        } catch (IOException e) {
            out.println("Unable to read input: " + e.getMessage());
            return null;
        }
    }
}
