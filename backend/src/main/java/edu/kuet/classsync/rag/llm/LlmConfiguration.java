package edu.kuet.classsync.rag.llm;

import java.time.Clock;
import java.time.Duration;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

@Configuration
public class LlmConfiguration {

    private static final Logger log = LoggerFactory.getLogger(LlmConfiguration.class);

    @Bean
    LlmClient llmClient(
            @Value("${LLM_API_KEY:}") String apiKey,
            @Value("${LLM_MODEL:gemini-flash-latest}") String model,
            @Value("${LLM_BASE_URL:https://generativelanguage.googleapis.com}") String baseUrl) {
        String cleanKey = apiKey == null ? "" : apiKey.trim();
        String cleanModel = model == null || model.isBlank() ? "gemini-flash-latest" : model.trim();
        String cleanBase = baseUrl == null || baseUrl.isBlank()
                ? "https://generativelanguage.googleapis.com"
                : baseUrl.trim();
        if (cleanKey.isBlank()) {
            log.info("LLM_API_KEY is not set; using deterministic FallbackLlmClient");
            return new FallbackLlmClient();
        }

        log.info("Configuring GeminiLlmAdapter with model={} baseUrl={}", cleanModel, cleanBase);
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(Duration.ofSeconds(5));
        requestFactory.setReadTimeout(Duration.ofSeconds(20));
        RestClient restClient = RestClient.builder()
                .baseUrl(cleanBase)
                .requestFactory(requestFactory)
                .build();
        return new GeminiLlmAdapter(restClient, cleanKey, cleanModel);
    }

    @Bean
    @ConditionalOnMissingBean
    Clock systemClock() {
        return Clock.systemUTC();
    }
}
