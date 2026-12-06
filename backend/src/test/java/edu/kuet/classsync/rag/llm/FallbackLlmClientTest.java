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
                "Here is what I found:\n\n- **Quiz postponed** (NOTICE): Sunday quiz moved to Monday.");
    }

    @Test
    void complete_formatsRoutineSlotsAsBullets() {
        String answer = client.complete("""
                Retrieved documents:
                - [ROUTINE] SEC - B THURSDAY routine: 08:50-09:40 CSE 3217 Mobile Computing, room B-306; 14:30-17:00 CSE 3230 Seminar, room CSE-306
                """, "Thursday routine");

        assertThat(answer).contains("### SEC - B THURSDAY routine")
                .contains("\n- 08:50-09:40 CSE 3217 Mobile Computing, room B-306")
                .contains("\n- 14:30-17:00 CSE 3230 Seminar, room CSE-306");
    }

    @Test
    void complete_withoutRetrievedDocumentsExplainsNoInformationWasFound() {
        assertThat(client.complete("Retrieved documents:\n", "What time is class?"))
                .contains("could not find relevant class information");
    }
}
