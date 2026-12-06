package edu.kuet.classsync.rag.llm;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import edu.kuet.classsync.common.exception.ServiceUnavailableException;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

class GeminiLlmAdapterTest {

    private static final String BASE_URL = "https://generativelanguage.googleapis.com";
    private static final String ENDPOINT =
            BASE_URL + "/v1beta/models/gemini-test:generateContent?key=test-key";

    @Test
    void complete_adaptsGeminiRequestAndResponse() {
        RestClient.Builder builder = RestClient.builder().baseUrl(BASE_URL);
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        GeminiLlmAdapter client = new GeminiLlmAdapter(builder.build(), "test-key", "gemini-test");
        server.expect(requestTo(ENDPOINT))
                .andExpect(method(HttpMethod.POST))
                .andExpect(content().json("""
                        {
                          "systemInstruction":{"parts":[{"text":"%s\\n\\nContext"}]},
                          "contents":[{"role":"user","parts":[{"text":"When is the quiz?"}]}]
                        }""".formatted(GeminiLlmAdapter.SYSTEM_INSTRUCTIONS)))
                .andRespond(withSuccess("""
                        {"candidates":[{"content":{"parts":[{"text":"The quiz is Monday.","thoughtSignature":"sig123"}],"role":"model"},"finishReason":"STOP"}],"modelVersion":"gemini-flash-latest"}
                        """, MediaType.APPLICATION_JSON));

        assertThat(client.complete("Context", "When is the quiz?")).isEqualTo("The quiz is Monday.");
        server.verify();
    }

    @Test
    void complete_skipsThoughtPartsAndJoinsVisibleParts() {
        RestClient.Builder builder = RestClient.builder().baseUrl(BASE_URL);
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        GeminiLlmAdapter client = new GeminiLlmAdapter(builder.build(), "test-key", "gemini-test");
        server.expect(requestTo(ENDPOINT))
                .andRespond(withSuccess("""
                        {"candidates":[{"content":{"parts":[
                          {"text":"internal reasoning","thought":true},
                          {"text":"### Assignments"},
                          {"text":"- **Lab 1**: Due Friday"}
                        ]}}]}
                        """, MediaType.APPLICATION_JSON));

        assertThat(client.complete("Context", "List assignments"))
                .isEqualTo("### Assignments\n- **Lab 1**: Due Friday");
        server.verify();
    }

    @Test
    void complete_providerFailureThrowsServiceUnavailable() {
        RestClient.Builder builder = RestClient.builder().baseUrl(BASE_URL);
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        GeminiLlmAdapter client = new GeminiLlmAdapter(builder.build(), "test-key", "gemini-test");
        server.expect(requestTo(ENDPOINT)).andRespond(withServerError());

        assertThatThrownBy(() -> client.complete("Context", "Question"))
                .isInstanceOf(ServiceUnavailableException.class)
                .hasMessage("Assistant temporarily unavailable");
        server.verify();
    }
}
