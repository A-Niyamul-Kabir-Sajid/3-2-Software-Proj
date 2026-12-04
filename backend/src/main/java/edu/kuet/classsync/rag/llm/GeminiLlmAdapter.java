package edu.kuet.classsync.rag.llm;

import edu.kuet.classsync.common.exception.ServiceUnavailableException;
import java.util.List;
import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/** Adapts the Gemini generateContent HTTP contract to {@link LlmClient}. */
public class GeminiLlmAdapter implements LlmClient {

    private static final String SYSTEM_INSTRUCTIONS =
            "You are the ClassSync class assistant. Answer using only the supplied class documents. "
                    + "If they do not contain the answer, say so instead of guessing.";

    private final RestClient restClient;
    private final String apiKey;
    private final String model;

    public GeminiLlmAdapter(RestClient restClient, String apiKey, String model) {
        this.restClient = restClient;
        this.apiKey = apiKey;
        this.model = model;
    }

    @Override
    public String complete(String systemPrompt, String userPrompt) {
        GeminiRequest request = new GeminiRequest(
                new Content(List.of(new Part(SYSTEM_INSTRUCTIONS + "\n\n" + systemPrompt))),
                List.of(new GeminiContent("user", List.of(new Part(userPrompt)))));
        try {
            GeminiResponse response = restClient.post()
                    .uri(uriBuilder -> uriBuilder
                            .path("/v1beta/models/{model}:generateContent")
                            .queryParam("key", apiKey)
                            .build(model))
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(request)
                    .retrieve()
                    .body(GeminiResponse.class);
            String text = firstText(response);
            if (text == null || text.isBlank()) {
                throw new ServiceUnavailableException("Assistant temporarily unavailable");
            }
            return text.trim();
        } catch (RestClientException ex) {
            throw new ServiceUnavailableException("Assistant temporarily unavailable", ex);
        }
    }

    private static String firstText(GeminiResponse response) {
        if (response == null || response.candidates() == null || response.candidates().isEmpty()) {
            return null;
        }
        GeminiContent content = response.candidates().get(0).content();
        if (content == null || content.parts() == null || content.parts().isEmpty()) {
            return null;
        }
        return content.parts().get(0).text();
    }

    private record GeminiRequest(Content systemInstruction, List<GeminiContent> contents) { }

    private record Content(List<Part> parts) { }

    private record GeminiContent(String role, List<Part> parts) { }

    private record Part(String text) { }

    private record GeminiResponse(List<Candidate> candidates) { }

    private record Candidate(GeminiContent content) { }
}
