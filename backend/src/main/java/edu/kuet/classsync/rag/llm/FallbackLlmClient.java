package edu.kuet.classsync.rag.llm;

import java.util.ArrayList;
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
        List<String> formatted = new ArrayList<>();
        for (String doc : documents) {
            formatted.add(formatDocument(doc));
        }
        return "Here is what I found:\n\n" + String.join("\n\n", formatted);
    }

    private static String formatDocument(String doc) {
        int closeBracket = doc.indexOf(']');
        if (closeBracket < 3) {
            return doc;
        }
        String type = doc.substring(3, closeBracket).trim();
        String rest = doc.substring(closeBracket + 1).trim();
        int colon = rest.indexOf(':');
        if (colon < 0) {
            return "- **" + type + "**: " + rest;
        }
        String title = rest.substring(0, colon).trim();
        String body = rest.substring(colon + 1).trim();
        if ("ROUTINE".equalsIgnoreCase(type) && !body.isBlank()) {
            StringBuilder sb = new StringBuilder("### ").append(title);
            for (String slot : body.split(";\\s*")) {
                if (!slot.isBlank()) {
                    sb.append("\n- ").append(slot.trim());
                }
            }
            return sb.toString();
        }
        return "- **" + title + "** (" + type + "): " + body;
    }
}
