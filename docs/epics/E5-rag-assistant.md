# E5 — AI (RAG) Assistant

| Field | Value |
|---|---|
| Status | **Done** |
| Owner | Dev3 |
| Reviewer | Dev1 |
| Branch | `feature/E5-rag-assistant` |
| Depends on | E1, E2, E3 (it reads routine, notices and assignments, and acts on the routine) |
| Blocks | none |
| Rubric targets | patterns Adapter, Facade, Command, State; table `assistant_actions`; at least 5 unit + 2 IT |

## Goal
A user writes **one prompt**. The assistant either:
1. **answers a question** using class data (retrieval-augmented), citing its sources, or
2. **proposes a change** (e.g. "move Sunday CSE 3201 to 10:00"). It shows a preview and applies the change **only after the CR/Teacher confirms**. If the prompt is unclear, it asks a clarifying question instead of guessing.

Students may only ask questions; action prompts from a student get the answer "Only CR or teachers can make changes."

**Keep it small and deterministic.** Tests use a fake LLM, so CI never calls a real API, and the app must also work when no API key is set (fallback mode).

## Stories

### E5-S1 LLM Adapter (Google Gemini API)
**Provider: Google Gemini API** (Generative Language API). Get a free API key from [Google AI Studio](https://aistudio.google.com/app/apikey). No other provider is implemented.

- `rag.llm.LlmClient` interface: `String complete(String systemPrompt, String userPrompt)` and `String completeJson(String systemPrompt, String userPrompt)` (asks for a JSON-only reply, used by the intent parser).
- **Adapter pattern**: `GeminiLlmAdapter implements LlmClient` wraps Gemini's REST API with Spring `RestClient` (no extra SDK dependency), adapting Gemini's request/response JSON to `LlmClient`:
  - Request: `POST {GEMINI_BASE_URL}/models/{GEMINI_MODEL}:generateContent`, header `x-goog-api-key: {GEMINI_API_KEY}` (never put the key in the URL, because URLs get logged).
  - Body:
    ```json
    { "systemInstruction": { "parts": [{ "text": "<system prompt>" }] },
      "contents": [{ "role": "user", "parts": [{ "text": "<user prompt + retrieved context>" }] }],
      "generationConfig": { "temperature": 0.2, "maxOutputTokens": 1024 } }
    ```
    For `completeJson`, add `"responseMimeType": "application/json"` to `generationConfig`.
  - Response: read `candidates[0].content.parts[0].text`. If `candidates` is empty or `promptFeedback.blockReason` is set, treat it as a provider error.
- Config (`application.properties`, all from env):
  ```properties
  gemini.api-key=${GEMINI_API_KEY:}
  gemini.model=${GEMINI_MODEL:gemini-2.5-flash}
  gemini.base-url=${GEMINI_BASE_URL:https://generativelanguage.googleapis.com/v1beta}
  ```
- `FallbackLlmClient`: used when `GEMINI_API_KEY` is empty (local dev without a key, CI). It returns a template answer built from the top retrieved documents ("Here is what I found: …").
- Selected via a config bean: `GeminiLlmAdapter` if `gemini.api-key` is set, otherwise `FallbackLlmClient`. Tests override it with `FakeLlmClient`.
- HTTP 429 (free-tier rate limit) and 5xx from Gemini are provider errors (see below). Do not retry in a loop.
- Timeouts: connect 5 s, read 20 s. Provider errors throw a new `common.exception.ServiceUnavailableException("Assistant temporarily unavailable")`, which `GlobalExceptionHandler` maps to **503**.
- Implementation uses Gemini `generateContent`; `.env.example` documents the optional `LLM_API_KEY`, `LLM_MODEL`, and `LLM_BASE_URL`.

### E5-S2 Retrieval
- `rag.retrieval.Document{sourceType: NOTICE|ASSIGNMENT|ROUTINE, sourceId, title, text}`.
- `DocumentCollector` builds documents from the DB on demand: each notice, each PUBLISHED assignment (with subject and due date), and one document per routine day.
- `Retriever` interface with `List<ScoredDocument> top(String query, int k)`. Implement `KeywordRetriever` (lower-case tokenising, stop-word removal, TF-IDF-like scoring). This is simple, deterministic and needs no vector DB. The interface leaves room for an embedding retriever later.
- `DocumentCollector` reads notices, published assignments, and routine days from their repositories on demand; no stale secondary index is maintained.

### E5-S3 Ask (Facade)
**Facade**: `RagFacade.ask(User user, String prompt)` hides intent detection, retrieval, prompt building, the LLM call and response mapping.

`AssistantController` at `/api/v1/assistant`:
| Method | Path | Role | Response |
|---|---|---|---|
| POST | `/assistant/ask` | any authenticated | `{prompt}` → 200 `AssistantReply` |
| POST | `/assistant/actions/{id}/confirm` | CR, TEACHER (the creator of the action) | 200 `{status:"APPLIED", result}` |
| POST | `/assistant/actions/{id}/cancel` | creator | 200 `{status:"CANCELLED"}` |
| POST | `/assistant/actions/{id}/undo` | CR, TEACHER | 200 `{status:"UNDONE"}`; only for APPLIED actions |
| GET | `/assistant/actions?status=PENDING` | CR, TEACHER | the user's actions |

`AssistantReply`:
```json
{ "type": "ANSWER | CLARIFY | CONFIRM",
  "message": "…",
  "sources": [{"type":"NOTICE","id":3,"title":"Quiz postponed"}],
  "action": { "id": 7, "summary": "Move CSE 3201 on SUNDAY 08:00 → 10:00", "before": {...}, "after": {...} } }
```
The ask endpoint is available to authenticated users and returns answers with citations, clarifying questions, or action previews.

### E5-S4 Actions: Command + State
**Intent parsing** (`rag.intent.IntentParser`): a deterministic rule-based parser recognizes routine move/shift/change prompts and notice prompts. It does not use the LLM to infer actions.
- Missing fields and ambiguous routine slots (e.g. multiple matching slots without a current time) produce `type: CLARIFY`, with a question listing the available options.

**Command pattern** in `rag.command`:
```
AssistantCommand (interface): String summary(); Object before(); Object after(); Object execute(); void undo();
  UpdateRoutineSlotCommand  (uses E2 RoutineService; undo restores old day/time)
  CreateNoticeCommand       (uses E2 NoticeService; undo deletes the created notice)
CommandFactory.from(ParsedIntent, User) -> CommandResolution
```

**State pattern** for an action's lifecycle. `AssistantAction` entity: `createdBy`, `prompt`, `commandType`, `payloadJson`, `status`, `resultJson`. Table `assistant_actions`.
```
ActionStatus: PENDING -> APPLIED | CANCELLED ; APPLIED -> UNDONE
ActionState implementations: PendingState(confirm, cancel OK), AppliedState(undo OK), CancelledState / UndoneState (everything -> 409)
```
The flow is: ask → parse → command → save PENDING → reply CONFIRM. On confirm, rebuild the command from its payload → `execute()` in a transaction → APPLIED. Routine undo restores that action's original slot values without invoking global routine undo; notice undo deletes only the notice created by that action.

Routes are `POST /api/v1/assistant/actions/{id}/confirm`, `/cancel`, `/undo`, and `GET /api/v1/assistant/actions?status=PENDING`. Mutations are scoped to the action creator; confirm and undo also enforce CR/TEACHER roles.

### E5-S5 Frontend
- The assistant page uses `Api.post('/assistant/ask')`.
- `ANSWER` renders text plus source chips that link to the notice or assignment.
- `CLARIFY` renders the question; the user replies in the same input.
- `CONFIRM` renders a card with the summary, a before→after diff and **Confirm / Cancel** buttons. After confirming it shows "Applied", with an Undo button.
- The mock assistant response has been replaced by the API-backed flow. Assistant writes bypass the offline queue.

### E5-S6 Tests
Use `FakeLlmClient` (a test bean that returns canned strings) everywhere.

Unit tests:
1. `KeywordRetrieverTest.top_returnsMostRelevantNoticeFirst`
2. `IntentParserTest.movePrompt_parsesSubjectDayAndTimes`
3. `IntentParserTest.ambiguousPrompt_returnsClarify`
4. `UpdateRoutineSlotCommandTest.execute_thenUndo_restoresOriginalTime`
5. `ActionStateTest.cancelled_confirm_throwsConflict`
6. `RagFacadeTest.studentActionPrompt_isRefused`

Integration tests:
1. `AssistantControllerIT.ask_question_returnsAnswerWithSources`
2. `AssistantControllerIT.movePrompt_confirm_updatesRoutine`
3. `AssistantControllerIT.confirm_asStudent_returns403`

## Definition of Done
- [x] Q&A works with no API key (fallback) and with a key
- [x] CR: "move Sunday CSE 3201 to 10:00" → preview → Confirm → the routine changes → Undo restores it
- [x] An unclear prompt gets a clarifying question; a student cannot trigger actions
- [x] No API keys in code; `LLM_API_KEY` is documented in `.env.example`
- [x] ≥ 5 unit + 2 IT green; `docs/agent.md` updated
