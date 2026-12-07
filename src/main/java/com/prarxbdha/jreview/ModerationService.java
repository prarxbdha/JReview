package com.prarxbdha.jreview;

import java.util.Locale;

/**
 * Owns the moderation rules. The CLI knows nothing about Ollama,
 * and the client knows nothing about what the labels mean.
 */
public class ModerationService {

    /** The rule order is written into the system prompt so the model applies it. */
    static final String INSTRUCTIONS = """
            Classify this e-commerce review.
            Choose TOXIC first for harassment, hate, threats, or personal abuse.
            Then SPAM for promotions, affiliate links, giveaways, phishing, or fake content.
            Otherwise choose VERIFIED for a genuine first-hand opinion.
            A negative review is still VERIFIED if it is a real experience.
            Reply with only the JSON object {"verdict":"TOXIC|SPAM|VERIFIED"}.

            Rules:
            - TOXIC: Harassment, hate, threats, or personal abuse.
            - SPAM: Promotion, affiliate links, giveaways, phishing, or fake content.
            - VERIFIED: A genuine first-hand opinion. Positive or negative.
            """;

    private final OllamaClient ollama;

    public ModerationService(OllamaClient ollama) {
        this.ollama = ollama;
    }

    /** Unknown labels throw instead of silently becoming VERIFIED. */
    public Verdict moderate(String review) {
        String choice = ollama.choose(INSTRUCTIONS, review);
        try {
            return Verdict.valueOf(choice.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("Ollama returned an unknown label: " + choice);
        }
    }
}
