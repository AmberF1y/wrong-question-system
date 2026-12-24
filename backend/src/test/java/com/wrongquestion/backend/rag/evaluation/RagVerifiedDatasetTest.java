package com.wrongquestion.backend.rag.evaluation;

import static org.junit.jupiter.api.Assertions.*;

import com.wrongquestion.backend.rag.*;
import com.wrongquestion.backend.rag.evaluation.RagPairedBenchmarkTest.*;
import com.wrongquestion.backend.rag.evaluation.RagRealModelBenchmarkTest.*;

import org.junit.jupiter.api.Test;

import tools.jackson.databind.ObjectMapper;

import java.nio.file.*;
import java.util.*;

/** Offline replay of both strategies, including long documents in the first regression suite. */
class RagVerifiedDatasetTest {
    private static final Path BASE = Path.of("../evaluation/rag/verified");
    private final ObjectMapper json = new ObjectMapper();

    @Test
    void labelsIdentifyDistinctTargetDocumentsAndActualChunks() throws Exception {
        var corpus = BASE.resolve("dataset.json");
        var docs = RagEvaluation.read(corpus).documents();
        var labels =
                json.readValue(Files.readString(BASE.resolve("queries.json")), Questions.class);
        RagRealModelBenchmarkTest.validate(labels, docs, RagRealModelBenchmarkTest.chunks(docs));
        assertEquals(RagEvaluation.sha(corpus), labels.corpusSha256());
        assertEquals(107, docs.size());
        assertEquals(84, labels.queries().size());
        var target = json.readTree(Files.readString(BASE.resolve("parts.json")));
        Set<Long> used = new HashSet<>();
        for (var q : labels.queries()) {
            var parts = target.get(q.id());
            assertNotNull(parts, q.id());
            for (var t : parts) if (!t.isNull()) assertTrue(used.add(t.asLong()), q.id());
            if (!q.checks().isEmpty()) {
                assertEquals(q.checks().size(), parts.size(), q.id());
                for (int i = 0; i < parts.size(); i++)
                    assertEquals(q.checks().get(i).questionId(), parts.get(i).asLong());
            } else assertTrue(parts.get(parts.size() - 1).isNull(), q.id());
        }
    }

    @Test
    void replaysPairedRankingThroughSplitterRerankerAndSharedBudget() throws Exception {
        for (var suite : List.of("dev", "test", "v1", "v2")) {
            var ranks =
                    json.readValue(
                            Files.readString(BASE.resolve("runs/ranking/" + suite + ".json")),
                            Rankings.class);
            var path =
                    BASE.resolve(
                            switch (suite) {
                                case "v1" -> "../real/queries-v1.json";
                                case "v2" -> "../expanded/queries.json";
                                default -> "queries.json";
                            });
            assertEquals(RagEvaluation.sha(path), ranks.labels());
            var labels = json.readValue(Files.readString(path), Questions.class);
            var subset =
                    labels.queries().stream()
                            .filter(
                                    q ->
                                            q.split()
                                                    .equals(
                                                            suite.equals("dev")
                                                                    ? "development"
                                                                    : "holdout"))
                            .toList();
            assertEquals(
                    subset.stream().map(Query::id).toList(),
                    ranks.rows().stream().map(Row::id).toList());
            for (int i = 0; i < subset.size(); i++) {
                var q = subset.get(i);
                var row = ranks.rows().get(i);
                verify(row.before(), ranks);
                var parts = RagPairedBenchmarkTest.parts(q);
                assertEquals(parts.size() > 1, row.split() != null, q.id());
                if (row.split() != null) {
                    assertEquals(
                            parts,
                            row.split().parts().stream().map(Segment::question).toList(),
                            q.id());
                    verify(row.split(), ranks);
                }
            }
        }
    }

    private static void verify(Plan plan, Rankings ranks) {
        var groups = new ArrayList<List<RagRetriever.Evidence>>();
        for (var part : plan.parts()) {
            var pool = part.pool().stream().map(RagVerifiedDatasetTest::evidence).toList();
            var kept =
                    RagReranker.select(
                            pool,
                            new RagReranker.Scores(part.scores(), part.tokens()),
                            ranks.threshold());
            groups.add(kept);
        }
        var actual = RagQueryPlan.merge(groups, ranks.topK());
        assertEquals(plan.refs(), actual.indices());
        assertEquals(
                plan.hits().candidates().stream().map(RagVerifiedDatasetTest::evidence).toList(),
                actual.sources());
    }

    private static RagRetriever.Evidence evidence(Candidate c) {
        long chunkKey = (c.questionId() << 32) + c.chunkNumber();
        var doc =
                new RagRetriever.Document(chunkKey, c.questionId(), c.chunkNumber(), "", "", null);
        return new RagRetriever.Evidence(
                new RagRetriever.Hit(doc, c.rankScore(), c.method()),
                0,
                c.cosineSimilarity(),
                null,
                null,
                List.of(),
                c.keywordCoverage());
    }
}
