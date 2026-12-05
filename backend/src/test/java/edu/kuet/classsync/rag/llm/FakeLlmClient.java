package edu.kuet.classsync.rag.llm;

/** Reusable canned provider for RAG unit tests. */
public class FakeLlmClient implements LlmClient {

    private final String answer;
    private String systemPrompt;
    private String userPrompt;

    public FakeLlmClient(String answer) {
        this.answer = answer;
    }

    @Override
    public String complete(String systemPrompt, String userPrompt) {
        this.systemPrompt = systemPrompt;
        this.userPrompt = userPrompt;
        return answer;
    }

    public String systemPrompt() {
        return systemPrompt;
    }

    public String userPrompt() {
        return userPrompt;
    }
}
