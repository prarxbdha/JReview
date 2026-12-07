package com.prarxbdha.jreview;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** Tests the JSON we send and the JSON we read, without a running Ollama. */
class OllamaClientTest {

    private final OllamaClient client = new OllamaClient("http://ollama.test", "gemma4:12b");

    @Test
    void requestBodyHasModelSchemaAndFlags() {
        String body = client.buildRequestBody("Classify", "Buy now!");

        assertTrue(body.contains("\"model\":\"gemma4:12b\""));
        assertTrue(body.contains("\"stream\":false"));
        assertTrue(body.contains("\"think\":false"));
        assertTrue(body.contains("\"enum\":[\"VERIFIED\",\"SPAM\",\"TOXIC\"]"));
        assertTrue(body.contains("Buy now!"));
    }

    @Test
    void readsTheVerdictFromOllamasAnswer() {
        String answer = "{\"message\":{\"role\":\"assistant\",\"content\":\"{\\\"verdict\\\":\\\"SPAM\\\"}\"},\"done\":true}";

        assertEquals("SPAM", client.readVerdict(answer));
    }

    @Test
    void malformedAnswerIsRejected() {
        String answer = "{\"message\":{\"role\":\"assistant\",\"content\":\"not json\"},\"done\":true}";

        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> client.readVerdict(answer));
        assertTrue(error.getMessage().contains("malformed"));
    }
}
