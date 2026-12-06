package edu.kuet.classsync.rag.retrieval;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import org.springframework.stereotype.Service;

/** Deterministic TF-IDF-like retrieval over the current class documents. */
@Service
public class KeywordRetriever implements Retriever {

    private static final Pattern TOKEN_SPLITTER = Pattern.compile("[^\\p{L}\\p{N}]+");
    private static final Set<String> STOP_WORDS = Set.of(
            "a", "an", "and", "are", "as", "at", "be", "by", "for", "from",
            "how", "i", "in", "is", "it", "of", "on", "or", "that", "the",
            "to", "was", "what", "when", "where", "which", "who", "with");

    private final DocumentCollector documentCollector;

    public KeywordRetriever(DocumentCollector documentCollector) {
        this.documentCollector = documentCollector;
    }

    @Override
    public List<ScoredDocument> top(String query, int k) {
        return topInDocuments(query, documentCollector.collect(), k);
    }

    public List<ScoredDocument> topInDocuments(String query, List<Document> documents, int k) {
        if (query == null || query.isBlank() || k <= 0 || documents == null || documents.isEmpty()) {
            return List.of();
        }
        Set<String> queryTerms = new HashSet<>(tokens(query));
        if (queryTerms.isEmpty()) {
            return List.of();
        }

        Map<Document, Map<String, Integer>> frequencies = new HashMap<>();
        Map<String, Integer> documentFrequency = new HashMap<>();
        for (Document document : documents) {
            Map<String, Integer> termFrequency = termFrequencies(document);
            frequencies.put(document, termFrequency);
            termFrequency.keySet().forEach(term -> documentFrequency.merge(term, 1, Integer::sum));
        }

        List<ScoredDocument> scored = new ArrayList<>();
        for (Document document : documents) {
            Map<String, Integer> termFrequency = frequencies.get(document);
            double score = queryTerms.stream()
                    .filter(termFrequency::containsKey)
                    .mapToDouble(term -> (1 + Math.log(termFrequency.get(term)))
                            * Math.log(1 + (double) documents.size()
                                    / (1 + documentFrequency.get(term))))
                    .sum();
            if (score > 0) {
                scored.add(new ScoredDocument(document, score));
            }
        }

        return scored.stream()
                .sorted(Comparator.comparingDouble(ScoredDocument::score).reversed()
                        .thenComparing(item -> item.document().sourceType().name())
                        .thenComparing(item -> item.document().title())
                        .thenComparing(item -> item.document().sourceId(),
                                Comparator.nullsLast(Comparator.naturalOrder())))
                .limit(k)
                .toList();
    }

    private static Map<String, Integer> termFrequencies(Document document) {
        Map<String, Integer> frequencies = new HashMap<>();
        tokens(document.title()).forEach(token -> frequencies.merge(token, 2, Integer::sum));
        tokens(document.text()).forEach(token -> frequencies.merge(token, 1, Integer::sum));
        if (document.sourceType() != null) {
            tokens(document.sourceType().name()).forEach(token -> frequencies.merge(token, 1, Integer::sum));
        }
        return frequencies;
    }

    private static List<String> tokens(String text) {
        if (text == null || text.isBlank()) {
            return List.of();
        }
        List<String> tokens = new ArrayList<>();
        for (String raw : TOKEN_SPLITTER.split(text.toLowerCase(Locale.ROOT))) {
            if (!raw.isBlank() && !STOP_WORDS.contains(raw)) {
                tokens.add(normalizeToken(raw));
            }
        }
        return tokens;
    }

    private static String normalizeToken(String token) {
        if (token.length() <= 3) {
            return token;
        }
        if (token.endsWith("ies") && token.length() > 4) {
            return token.substring(0, token.length() - 3) + "y";
        }
        if (token.endsWith("zes") && token.length() > 4) {
            return token.substring(0, token.length() - 2);
        }
        if ((token.endsWith("ses") || token.endsWith("ches") || token.endsWith("shes")) && token.length() > 4) {
            return token.substring(0, token.length() - 2);
        }
        if (token.endsWith("s") && !token.endsWith("ss")) {
            return token.substring(0, token.length() - 1);
        }
        return token;
    }
}
