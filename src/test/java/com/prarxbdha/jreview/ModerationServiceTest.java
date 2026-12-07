package com.prarxbdha.jreview;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

class ModerationServiceTest {

    /** A fake Ollama that always answers with the given label. No network needed. */
    private static ModerationService serviceAnswering(String label) {
        OllamaClient fake = new OllamaClient("http://unused", "unused") {
            @Override
            public String choose(String instructions, String review) {
                return label;
            }
        };
        return new ModerationService(fake);
    }

    @Test
    void mapsToxicToToxic() {
        assertEquals(Verdict.TOXIC, serviceAnswering("TOXIC").moderate("You idiots deserve this."));
    }

    @Test
    void mapsPromotionToSpam() {
        assertEquals(Verdict.SPAM, serviceAnswering("SPAM").moderate("Click my affiliate link!"));
    }

    @Test
    void negativeButGenuineReviewIsVerified() {
        assertEquals(Verdict.VERIFIED,
                serviceAnswering("VERIFIED").moderate("This broke after two days. Very disappointed."));
    }

    @Test
    void unknownLabelFailsInsteadOfBecomingVerified() {
        assertThrows(IllegalArgumentException.class,
                () -> serviceAnswering("BANANA").moderate("Unknown result"));
    }
}
