package edu.kuet.classsync.rag.retrieval;

import java.util.List;

public interface Retriever {

    List<ScoredDocument> top(String query, int k);
}
