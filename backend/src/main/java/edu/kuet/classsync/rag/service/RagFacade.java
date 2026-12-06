package edu.kuet.classsync.rag.service;

import edu.kuet.classsync.common.exception.ServiceUnavailableException;
import edu.kuet.classsync.rag.dto.AssistantReply;
import edu.kuet.classsync.rag.dto.AssistantSource;
import edu.kuet.classsync.rag.action.AssistantActionService;
import edu.kuet.classsync.rag.intent.IntentParser;
import edu.kuet.classsync.rag.intent.IntentType;
import edu.kuet.classsync.rag.llm.FallbackLlmClient;
import edu.kuet.classsync.rag.llm.LlmClient;
import edu.kuet.classsync.rag.retrieval.Retriever;
import edu.kuet.classsync.rag.retrieval.ScoredDocument;
import edu.kuet.classsync.user.entity.User;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/** Coordinates retrieval, grounded prompt construction, generation, and source mapping. */
@Service
public class RagFacade {

    private static final Logger log = LoggerFactory.getLogger(RagFacade.class);
    private static final int SOURCE_LIMIT = 5;
    private static final String SYSTEM_PROMPT = """
            Answer the user's question directly and concisely in clean Markdown (use a short heading and bullet points for lists or schedules; never dump raw document prefixes like [ROUTINE] or [NOTICE]).
            For class-specific questions (notices, assignments, routine), rely only on the retrieved ClassSync documents below and say if not found; for general or date/time questions, answer directly and helpfully.
            Retrieved documents:
            """;

    private final Retriever retriever;
    private final LlmClient llmClient;
    private final IntentParser intentParser;
    private final AssistantActionService actionService;

    public RagFacade(
            Retriever retriever,
            LlmClient llmClient,
            IntentParser intentParser,
            AssistantActionService actionService) {
        this.retriever = retriever;
        this.llmClient = llmClient;
        this.intentParser = intentParser;
        this.actionService = actionService;
    }

    public AssistantReply ask(User user, String prompt) {
        String normalizedPrompt = prompt == null ? "" : prompt.trim();
        var intent = intentParser.parse(normalizedPrompt);
        if (intent.type() != IntentType.QUESTION) {
            return actionService.prepare(user, normalizedPrompt, intent);
        }
        List<ScoredDocument> matches = retriever.top(normalizedPrompt, SOURCE_LIMIT);
        String context = matches.stream()
                .map(match -> "- [" + match.document().sourceType() + "] "
                        + match.document().title() + ": "
                        + match.document().text().replaceAll("\\s+", " ").trim())
                .reduce("", (left, right) -> left.isEmpty() ? right : left + "\n" + right);
        String fullPrompt = SYSTEM_PROMPT + context;
        String answer;
        try {
            answer = llmClient.complete(fullPrompt, normalizedPrompt);
        } catch (ServiceUnavailableException ex) {
            log.warn("External LLM call failed in RagFacade, falling back to formatted summary: {}", ex.getMessage());
            answer = new FallbackLlmClient().complete(fullPrompt, normalizedPrompt);
        }
        List<AssistantSource> sources = matches.stream()
                .map(match -> new AssistantSource(
                        match.document().sourceType(),
                        match.document().sourceId(),
                        match.document().title()))
                .toList();
        return new AssistantReply(AssistantReply.Type.ANSWER, answer, sources, null);
    }
}
