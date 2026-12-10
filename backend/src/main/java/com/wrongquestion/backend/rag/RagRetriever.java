package com.wrongquestion.backend.rag;

import org.springframework.stereotype.Component;

import java.util.*;
import java.util.regex.*;

/** Bounded exact retrieval for the local corpus; no approximate-vector-service dependency. */
@Component
public class RagRetriever {
    public record Document(
            long id,
            long questionId,
            int chunkNumber,
            String content,
            String documentHash,
            double[] vector) {}

    public record Hit(Document document, double score, String method) {}

    public record Evidence(
            Hit hit,
            double keywordScore,
            Double cosineSimilarity,
            Integer keywordRank,
            Integer semanticRank,
            List<String> matchedTerms,
            double keywordCoverage) {}

    public record Explanation(
            List<String> queryTerms,
            int documentCount,
            int keywordCandidateCount,
            int semanticCandidateCount,
            List<Evidence> results) {}

    private record Analysis(
            List<String> queryTerms,
            Map<Long, Map<String, Integer>> terms,
            Map<Long, Double> lexical,
            Map<Long, Double> similarity,
            Map<Long, Double> coverage) {}

    public record Diagnostic(
            long questionId, int chunkNumber, double keywordCoverage, Double cosineSimilarity) {}

    public enum Channels {
        KEYWORD,
        VECTOR,
        HYBRID
    }

    private static final double EVIDENCE_KEYWORD_COVERAGE = .10;
    private static final double EVIDENCE_VECTOR_SIMILARITY = .62;

    private static final Pattern TERMS =
            Pattern.compile("[\\p{IsHan}]+|[\\p{L}\\p{N}_]+", Pattern.UNICODE_CHARACTER_CLASS);
    private static final Set<String> STOP =
            Set.of(
                    "的", "了", "我", "你", "这", "那", "是", "在", "一个", "什么", "为什么", "怎么", "如何", "请问",
                    "可以", "帮我", "一下", "题目", "答案", "解析", "科目", "知识点", "错误答案", "正确答案");

    public List<String> tokenize(String text) {
        List<String> result = new ArrayList<>();
        var matcher = TERMS.matcher(text.toLowerCase(Locale.ROOT));
        while (matcher.find()) {
            String word = matcher.group();
            int[] points = word.codePoints().toArray();
            if (Character.UnicodeScript.of(points[0]) == Character.UnicodeScript.HAN) {
                if (points.length == 1) {
                    if (!STOP.contains(word)) result.add(word);
                }
                for (int i = 0; i + 1 < points.length; i++) {
                    String token = new String(points, i, 2);
                    if (!STOP.contains(token)) result.add(token);
                }
            } else if (!STOP.contains(word)) result.add(word);
        }
        return result;
    }

    public List<Hit> retrieve(
            String query,
            List<Document> documents,
            double[] queryVector,
            int topK,
            double minimumSimilarity,
            Long focusId) {
        return retrieve(query, documents, queryVector, topK, minimumSimilarity, focusId, false);
    }

    public List<Hit> retrieve(
            String query,
            List<Document> documents,
            double[] queryVector,
            int topK,
            double minimumSimilarity,
            Long focusId,
            boolean evidenceGateEnabled) {
        return explain(
                        query,
                        documents,
                        queryVector,
                        topK,
                        minimumSimilarity,
                        focusId,
                        Channels.HYBRID,
                        evidenceGateEnabled)
                .results()
                .stream()
                .map(Evidence::hit)
                .toList();
    }

    public Explanation explain(
            String query,
            List<Document> documents,
            double[] queryVector,
            int topK,
            double minimumSimilarity,
            Long focusId) {
        return explain(
                query, documents, queryVector, topK, minimumSimilarity, focusId, Channels.HYBRID);
    }

    public Explanation explain(
            String query,
            List<Document> documents,
            double[] queryVector,
            int topK,
            double minimumSimilarity,
            Long focusId,
            Channels channels) {
        return explain(
                query, documents, queryVector, topK, minimumSimilarity, focusId, channels, false);
    }

    public Explanation explain(
            String query,
            List<Document> documents,
            double[] queryVector,
            int topK,
            double minimumSimilarity,
            Long focusId,
            Channels channels,
            boolean evidenceGateEnabled) {
        if (topK < 1 || topK > 8)
            throw new IllegalArgumentException("topK must be between 1 and 8");
        var analysis = analyze(query, documents, channels == Channels.KEYWORD ? null : queryVector);
        List<String> queryTerms = analysis.queryTerms();
        Map<Long, Double> lexical = channels == Channels.VECTOR ? Map.of() : analysis.lexical();
        Map<Long, Double> semantic = new HashMap<>();
        analysis.similarity()
                .forEach(
                        (id, similarity) -> {
                            if (similarity >= minimumSimilarity) semantic.put(id, similarity);
                        });
        Map<Long, Double> fused = new HashMap<>();
        Map<Long, Document> byId = new HashMap<>();
        documents.forEach(d -> byId.put(d.id(), d));
        var keywordRanks = rank(lexical, fused, byId);
        var semanticRanks = rank(semantic, fused, byId);
        List<Document> ordered = new ArrayList<>(documents);
        ordered.sort(
                Comparator.<Document>comparingDouble(
                                d ->
                                        Objects.equals(focusId, d.questionId())
                                                ? 1 + fused.getOrDefault(d.id(), 0d)
                                                : fused.getOrDefault(d.id(), 0d))
                        .reversed()
                        .thenComparing(Document::questionId, Comparator.reverseOrder())
                        .thenComparingInt(Document::chunkNumber));
        List<Evidence> result = new ArrayList<>();
        Map<Long, Integer> perQuestion = new HashMap<>();
        for (Document doc : ordered) {
            boolean focus = Objects.equals(focusId, doc.questionId());
            double score = fused.getOrDefault(doc.id(), 0d);
            if ((score <= 0 && !focus) || perQuestion.getOrDefault(doc.questionId(), 0) >= 2)
                continue;
            double keywordCoverage = analysis.coverage().get(doc.id());
            Double similarity = semantic.get(doc.id());
            if (evidenceGateEnabled
                    && !focus
                    && keywordCoverage < EVIDENCE_KEYWORD_COVERAGE
                    && (similarity == null || similarity < EVIDENCE_VECTOR_SIMILARITY)) continue;
            String method =
                    focus
                            ? "FOCUS"
                            : lexical.containsKey(doc.id()) && semantic.containsKey(doc.id())
                                    ? "HYBRID"
                                    : semantic.containsKey(doc.id()) ? "SEMANTIC" : "KEYWORD";
            result.add(
                    new Evidence(
                            new Hit(doc, focus ? 1 + score : score, method),
                            lexical.getOrDefault(doc.id(), 0d),
                            similarity,
                            keywordRanks.get(doc.id()),
                            semanticRanks.get(doc.id()),
                            queryTerms.stream()
                                    .filter(t -> analysis.terms().get(doc.id()).containsKey(t))
                                    .toList(),
                            keywordCoverage));
            perQuestion.merge(doc.questionId(), 1, Integer::sum);
            if (result.size() == topK) break;
        }
        return new Explanation(
                queryTerms, documents.size(), lexical.size(), semantic.size(), List.copyOf(result));
    }

    public List<Diagnostic> diagnostics(
            String query, List<Document> documents, double[] queryVector) {
        var analysis = analyze(query, documents, queryVector);
        return documents.stream()
                .map(
                        doc ->
                                new Diagnostic(
                                        doc.questionId(),
                                        doc.chunkNumber(),
                                        analysis.coverage().get(doc.id()),
                                        analysis.similarity().get(doc.id())))
                .toList();
    }

    private Analysis analyze(String query, List<Document> documents, double[] queryVector) {
        List<String> queryTerms = tokenize(query).stream().distinct().sorted().toList();
        Map<Long, Map<String, Integer>> terms = new HashMap<>();
        Map<String, Integer> frequency = new HashMap<>();
        Map<Long, Integer> lengths = new HashMap<>();
        double average = 0;
        for (Document doc : documents) {
            var tokens = tokenize(doc.content());
            Map<String, Integer> counts = new HashMap<>();
            tokens.forEach(t -> counts.merge(t, 1, Integer::sum));
            terms.put(doc.id(), counts);
            lengths.put(doc.id(), tokens.size());
            average += tokens.size();
            counts.keySet().forEach(t -> frequency.merge(t, 1, Integer::sum));
        }
        average = Math.max(1, average / Math.max(1, documents.size()));
        Map<String, Double> weights = new HashMap<>();
        for (String term : queryTerms) {
            int df = frequency.getOrDefault(term, 0);
            weights.put(term, Math.log(1 + (documents.size() - df + 0.5) / (df + 0.5)));
        }
        double totalWeight = queryTerms.stream().mapToDouble(weights::get).sum();
        Map<Long, Double> lexical = new HashMap<>();
        Map<Long, Double> similarity = new HashMap<>();
        Map<Long, Double> coverage = new HashMap<>();
        for (Document doc : documents) {
            double score = 0;
            double matchedWeight = 0;
            for (String term : queryTerms) {
                int tf = terms.get(doc.id()).getOrDefault(term, 0);
                if (tf == 0) continue;
                double idf = weights.get(term);
                matchedWeight += idf;
                score +=
                        idf
                                * tf
                                * 2.2
                                / (tf + 1.2 * (0.25 + 0.75 * lengths.get(doc.id()) / average));
            }
            double keywordCoverage =
                    totalWeight == 0 ? 0 : Math.min(1, matchedWeight / totalWeight);
            coverage.put(doc.id(), keywordCoverage);
            if (score > 0) lexical.put(doc.id(), score);
            if (queryVector != null && doc.vector() != null)
                similarity.put(doc.id(), cosine(queryVector, doc.vector()));
        }
        return new Analysis(queryTerms, terms, lexical, similarity, coverage);
    }

    private Map<Long, Integer> rank(
            Map<Long, Double> scores, Map<Long, Double> fused, Map<Long, Document> documents) {
        var entries = new ArrayList<>(scores.entrySet());
        entries.sort(
                Map.Entry.<Long, Double>comparingByValue()
                        .reversed()
                        .thenComparingLong(e -> documents.get(e.getKey()).questionId())
                        .thenComparingInt(e -> documents.get(e.getKey()).chunkNumber())
                        .thenComparing(Map.Entry.comparingByKey()));
        Map<Long, Integer> ranks = new HashMap<>();
        for (int i = 0; i < Math.min(50, entries.size()); i++) {
            fused.merge(entries.get(i).getKey(), 1.0 / (60 + i + 1), Double::sum);
            ranks.put(entries.get(i).getKey(), i + 1);
        }
        return ranks;
    }

    public double cosine(double[] a, double[] b) {
        if (a.length != b.length || a.length == 0) return -1;
        double scaleA = 0, scaleB = 0;
        for (int i = 0; i < a.length; i++) {
            if (!Double.isFinite(a[i]) || !Double.isFinite(b[i])) return -1;
            scaleA = Math.max(scaleA, Math.abs(a[i]));
            scaleB = Math.max(scaleB, Math.abs(b[i]));
        }
        if (scaleA == 0 || scaleB == 0) return -1;
        double dot = 0, aa = 0, bb = 0;
        for (int i = 0; i < a.length; i++) {
            double x = a[i] / scaleA, y = b[i] / scaleB;
            dot += x * y;
            aa += x * x;
            bb += y * y;
        }
        return Math.max(-1, Math.min(1, dot / Math.sqrt(aa * bb)));
    }
}
