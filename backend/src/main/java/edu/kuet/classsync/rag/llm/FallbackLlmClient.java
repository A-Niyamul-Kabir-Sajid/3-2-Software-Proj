package edu.kuet.classsync.rag.llm;

import java.util.List;

/** Deterministic response built from the retrieved documents embedded in the system prompt. */
public class FallbackLlmClient implements LlmClient {

    private static final String NO_RESULTS =
            "Here is what I found: I could not find relevant class information for that question.";

    @Override
    public String complete(String systemPrompt, String userPrompt) {
        List<String> documents = systemPrompt.lines()
                .map(String::strip)
                .filter(line -> line.startsWith("- ["))
                .toList();
        if (documents.isEmpty()) {
            return NO_RESULTS;
        }
        return "Here is what I found: " + String.join("\n\n", documents);
    }
}
