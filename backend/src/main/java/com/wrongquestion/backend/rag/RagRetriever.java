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
            List<String> matchedTerms) {}

    public record Explanation(
            List<String> queryTerms,
            int documentCount,
            int keywordCandidateCount,
            int semanticCandidateCount,
            List<Evidence> results) {}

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
        return explain(query, documents, queryVector, topK, minimumSimilarity, focusId)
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
        if (topK < 1 || topK > 8)
            throw new IllegalArgumentException("topK must be between 1 and 8");
        List<String> queryTerms = tokenize(query).stream().distinct().sorted().toList();
        if (documents.isEmpty()) return new Explanation(queryTerms, 0, 0, 0, List.of());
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
        average = Math.max(1, average / documents.size());
        Map<Long, Double> lexical = new HashMap<>(), semantic = new HashMap<>();
        for (Document doc : documents) {
            double score = 0;
            for (String term : queryTerms) {
                int tf = terms.get(doc.id()).getOrDefault(term, 0);
                if (tf == 0) continue;
                double idf =
                        Math.log(
                                1
                                        + (documents.size() - frequency.get(term) + 0.5)
                                                / (frequency.get(term) + 0.5));
                score +=
                        idf
                                * tf
                                * 2.2
                                / (tf + 1.2 * (0.25 + 0.75 * lengths.get(doc.id()) / average));
            }
            if (score > 0) lexical.put(doc.id(), score);
            if (queryVector != null && doc.vector() != null) {
                double cosine = cosine(queryVector, doc.vector());
                if (cosine >= minimumSimilarity) semantic.put(doc.id(), cosine);
            }
        }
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
                            semantic.get(doc.id()),
                            keywordRanks.get(doc.id()),
                            semanticRanks.get(doc.id()),
                            queryTerms.stream()
                                    .filter(t -> terms.get(doc.id()).containsKey(t))
                                    .toList()));
            perQuestion.merge(doc.questionId(), 1, Integer::sum);
            if (result.size() == topK) break;
        }
        return new Explanation(
                queryTerms, documents.size(), lexical.size(), semantic.size(), List.copyOf(result));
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
