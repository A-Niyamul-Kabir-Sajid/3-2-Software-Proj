package edu.kuet.classsync.rag.llm;

import java.time.Clock;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

@Configuration
public class LlmConfiguration {

    @Bean
    LlmClient llmClient(
            @Value("${LLM_API_KEY:}") String apiKey,
            @Value("${LLM_MODEL:gemini-2.0-flash}") String model,
            @Value("${LLM_BASE_URL:https://generativelanguage.googleapis.com}") String baseUrl) {
        if (apiKey.isBlank()) {
            return new FallbackLlmClient();
        }

        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(Duration.ofSeconds(5));
        requestFactory.setReadTimeout(Duration.ofSeconds(20));
        RestClient restClient = RestClient.builder()
                .baseUrl(baseUrl)
                .requestFactory(requestFactory)
                .build();
        return new GeminiLlmAdapter(restClient, apiKey, model);
    }

    @Bean
    @ConditionalOnMissingBean
    Clock systemClock() {
        return Clock.systemUTC();
    }
}
