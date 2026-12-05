package edu.kuet.classsync.rag.llm;

/** Provider-neutral interface for generating a response from a system and user prompt. */
public interface LlmClient {

    String complete(String systemPrompt, String userPrompt);
}
