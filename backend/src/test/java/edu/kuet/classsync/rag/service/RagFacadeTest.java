package edu.kuet.classsync.rag.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;

import edu.kuet.classsync.rag.dto.AssistantReply;
import edu.kuet.classsync.rag.dto.AssistantSource;
import edu.kuet.classsync.rag.action.AssistantActionRepository;
import edu.kuet.classsync.rag.action.AssistantActionService;
import edu.kuet.classsync.rag.command.CommandFactory;
import edu.kuet.classsync.rag.intent.IntentParser;
import edu.kuet.classsync.rag.llm.FakeLlmClient;
import edu.kuet.classsync.rag.retrieval.Document;
import edu.kuet.classsync.rag.retrieval.Retriever;
import edu.kuet.classsync.rag.retrieval.ScoredDocument;
import edu.kuet.classsync.user.entity.Role;
import edu.kuet.classsync.user.entity.RoleName;
import edu.kuet.classsync.user.entity.User;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class RagFacadeTest {

    @Mock Retriever retriever;
    @Mock AssistantActionRepository actionRepository;
    @Mock CommandFactory commandFactory;

    @Test
    void ask_returnsAnswerAndCitationsForRetrievedDocuments() {
        Document notice = new Document(Document.SourceType.NOTICE, 3L, "Quiz postponed", "Moved to Monday.");
        given(retriever.top("When is the quiz?", 5)).willReturn(List.of(new ScoredDocument(notice, 1.5)));
        FakeLlmClient llm = new FakeLlmClient("The quiz is Monday.");
        RagFacade facade = new RagFacade(
                retriever, llm, new IntentParser(), new AssistantActionService(actionRepository, commandFactory));

        AssistantReply reply = facade.ask(user(), "  When is the quiz?  ");

        assertThat(reply.type()).isEqualTo(AssistantReply.Type.ANSWER);
        assertThat(reply.message()).isEqualTo("The quiz is Monday.");
        assertThat(reply.sources()).containsExactly(
                new AssistantSource(Document.SourceType.NOTICE, 3L, "Quiz postponed"));
        assertThat(llm.userPrompt()).isEqualTo("When is the quiz?");
        assertThat(llm.systemPrompt()).contains("Quiz postponed: Moved to Monday.");
    }

    @Test
    void studentActionPrompt_isRefused() {
        RagFacade facade = new RagFacade(
                retriever,
                new FakeLlmClient("unused"),
                new IntentParser(),
                new AssistantActionService(actionRepository, commandFactory));

        AssistantReply reply = facade.ask(user(), "Move Sunday CSE 3201 to 10:00");

        assertThat(reply.type()).isEqualTo(AssistantReply.Type.ANSWER);
        assertThat(reply.message()).isEqualTo("Only CR or teachers can make changes.");
        assertThat(reply.action()).isNull();
    }

    private static User user() {
        return User.builder()
                .name("Student")
                .email("student@test.local")
                .passwordHash("hash")
                .role(new Role(RoleName.STUDENT))
                .build();
    }
}
