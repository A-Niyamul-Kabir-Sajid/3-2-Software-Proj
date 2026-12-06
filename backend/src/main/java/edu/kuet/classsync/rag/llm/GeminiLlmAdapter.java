package edu.kuet.classsync.rag.llm;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import edu.kuet.classsync.common.exception.ServiceUnavailableException;
import java.util.List;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

/** Adapts the Gemini generateContent HTTP contract to {@link LlmClient}. */
public class GeminiLlmAdapter implements LlmClient {

    private static final Logger log = LoggerFactory.getLogger(GeminiLlmAdapter.class);
    static final String SYSTEM_INSTRUCTIONS =
            "You are the ClassSync class assistant. For classroom-specific questions (notices, assignments, forms, polls, routine, deadlines), "
                    + "answer using only the supplied class documents and never guess or invent classroom details. "
                    + "For general knowledge, study help, date/time, or conversational questions, answer directly and helpfully in clean Markdown.";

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
                new RequestContent(List.of(new RequestPart(SYSTEM_INSTRUCTIONS + "\n\n" + systemPrompt))),
                List.of(new GeminiContent("user", List.of(new RequestPart(userPrompt)))));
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
        } catch (RestClientResponseException ex) {
            log.warn("Gemini generateContent failed for model {} with HTTP {}: {}",
                    model, ex.getStatusCode().value(), ex.getResponseBodyAsString());
            throw new ServiceUnavailableException("Assistant temporarily unavailable", ex);
        } catch (RestClientException ex) {
            log.warn("Gemini generateContent failed for model {}: {}", model, ex.getMessage());
            throw new ServiceUnavailableException("Assistant temporarily unavailable", ex);
        }
    }

    private static String firstText(GeminiResponse response) {
        if (response == null || response.candidates() == null || response.candidates().isEmpty()) {
            return null;
        }
        ResponseContent content = response.candidates().get(0).content();
        if (content == null || content.parts() == null || content.parts().isEmpty()) {
            return null;
        }
        String visible = content.parts().stream()
                .filter(p -> p != null && !Boolean.TRUE.equals(p.thought()) && p.text() != null && !p.text().isBlank())
                .map(ResponsePart::text)
                .collect(Collectors.joining("\n"));
        if (!visible.isBlank()) {
            return visible;
        }
        return content.parts().stream()
                .filter(p -> p != null && p.text() != null && !p.text().isBlank())
                .map(ResponsePart::text)
                .collect(Collectors.joining("\n"));
    }

    private record GeminiRequest(RequestContent systemInstruction, List<GeminiContent> contents) { }

    private record RequestContent(List<RequestPart> parts) { }

    private record GeminiContent(String role, List<RequestPart> parts) { }

    private record RequestPart(String text) { }

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record GeminiResponse(List<Candidate> candidates) { }

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record Candidate(ResponseContent content) { }

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record ResponseContent(List<ResponsePart> parts) { }

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record ResponsePart(String text, Boolean thought) { }
}
