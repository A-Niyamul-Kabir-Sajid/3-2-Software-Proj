package edu.kuet.classsync.rag.retrieval;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class KeywordRetrieverTest {

    @Mock DocumentCollector documentCollector;
    @InjectMocks KeywordRetriever retriever;

    @Test
    void top_returnsMostRelevantNoticeFirst() {
        Document relevant = new Document(
                Document.SourceType.NOTICE, 3L, "Quiz postponed", "The Sunday quiz is postponed.");
        Document unrelated = new Document(
                Document.SourceType.ASSIGNMENT, 8L, "Lab report", "Submit the data structures report.");
        given(documentCollector.collect()).willReturn(List.of(unrelated, relevant));

        List<ScoredDocument> results = retriever.top("when is the Sunday quiz", 2);

        assertThat(results).extracting(item -> item.document().title())
                .containsExactly("Quiz postponed");
    }

    @Test
    void top_ignoresStopWordsAndNonPositiveLimits() {
        assertThat(retriever.top("the and or", 5)).isEmpty();
        assertThat(retriever.top("room", 0)).isEmpty();
    }
}
