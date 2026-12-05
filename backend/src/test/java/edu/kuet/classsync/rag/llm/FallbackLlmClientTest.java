package edu.kuet.classsync.rag.llm;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class FallbackLlmClientTest {

    private final FallbackLlmClient client = new FallbackLlmClient();

    @Test
    void complete_buildsTemplateFromRetrievedDocuments() {
        String answer = client.complete("""
                Answer using retrieved data.
                Retrieved documents:
                - [NOTICE] Quiz postponed: Sunday quiz moved to Monday.
                """, "When is the quiz?");

        assertThat(answer).isEqualTo(
                "Here is what I found: - [NOTICE] Quiz postponed: Sunday quiz moved to Monday.");
    }

    @Test
    void complete_withoutRetrievedDocumentsExplainsNoInformationWasFound() {
        assertThat(client.complete("Retrieved documents:\n", "What time is class?"))
                .contains("could not find relevant class information");
    }
}
