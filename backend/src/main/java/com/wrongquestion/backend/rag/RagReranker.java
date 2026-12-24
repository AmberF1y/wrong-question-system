package com.wrongquestion.backend.rag;

import com.wrongquestion.backend.ai.AiException;

import java.util.*;

/**
 * Filters only the already scoped, bounded candidates. Preserve the original RRF score and method.
 */
public final class RagReranker {
    private RagReranker() {}

    public record Scores(List<Double> values, Long input) {
        public Scores {
            if (values == null || values.stream().anyMatch(s -> s == null || !Double.isFinite(s))) {
                throw invalid();
            }
            values = List.copyOf(values);
        }
    }

    public static List<RagRetriever.Evidence> select(
            List<RagRetriever.Evidence> pool, Scores scores, double minimum) {
        if (pool.size() != scores.values().size() || !Double.isFinite(minimum)) throw invalid();
        // List.sort is stable, so scores tied within a group keep their original order.
        List<Integer> indices = new ArrayList<>();
        for (int i = 0; i < pool.size(); i++) {
            if (focused(pool.get(i)) || scores.values().get(i) >= minimum) indices.add(i);
        }
        indices.sort(
                Comparator.<Integer, Boolean>comparing(i -> !focused(pool.get(i)))
                        .thenComparing(
                                Comparator.comparingDouble((Integer i) -> scores.values().get(i))
                                        .reversed()));
        return indices.stream().map(pool::get).toList();
    }

    private static boolean focused(RagRetriever.Evidence candidate) {
        return "FOCUS".equals(candidate.hit().method());
    }

    static AiException invalid() {
        return new AiException("RAG_INVALID_OUTPUT", "重排模型返回的候选序号或分数无效", 502);
    }
}
