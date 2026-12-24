package com.wrongquestion.backend.rag.evaluation;

import static org.junit.jupiter.api.Assertions.*;

import com.wrongquestion.backend.rag.RagReranker;
import com.wrongquestion.backend.rag.RagRetriever;
import com.wrongquestion.backend.rag.evaluation.RagRealModelBenchmarkTest.*;

import org.junit.jupiter.api.Test;

import tools.jackson.databind.ObjectMapper;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

/** Offline regression. The archived ranks are model outputs, never production rules. */
class RagExpandedDatasetTest {
    private static final Path BASE = Path.of("../evaluation/rag/expanded");
    private final ObjectMapper json = new ObjectMapper();

    @Test
    void labelsMatchActualChunksAndUseSeparateSources() throws Exception {
        var corpus = BASE.resolve("dataset.json");
        var docs = RagEvaluation.read(corpus).documents();
        var labels =
                json.readValue(Files.readString(BASE.resolve("queries.json")), Questions.class);
        assertEquals(RagEvaluation.sha(corpus), labels.corpusSha256());
        assertEquals(267, docs.size());
        assertEquals(160, labels.queries().size());
        RagRealModelBenchmarkTest.validate(labels, docs, RagRealModelBenchmarkTest.chunks(docs));
        Set<Long> used = new HashSet<>();
        for (Query q : labels.queries()) {
            for (Check c : q.checks()) assertTrue(used.add(c.questionId()), q.id());
        }
        assertEquals(122, used.size());
    }

    @Test
    void replaysArchivedScoresAgainstProductionSelectionWithoutHttp() throws Exception {
        for (String split : List.of("development", "holdout")) {
            var path = BASE.resolve("runs/rerank-grounded/" + split + ".json");
            var report = json.readValue(Files.readString(path), Report.class);
            assertEquals(RagEvaluation.sha(BASE.resolve("queries.json")), report.queriesSha256());
            assertEquals(split.equals("development") ? 60 : 100, report.results().size());
            for (Result r : report.results()) {
                var expected = r.retrieval().get(RagRetriever.Channels.HYBRID).candidates();
                var rank = r.rerank();
                if (rank == null) {
                    assertTrue(expected.isEmpty(), r.query().id());
                    continue;
                }
                var pool = rank.pool().stream().map(RagExpandedDatasetTest::evidence).toList();
                var actual =
                        RagReranker.select(
                                pool,
                                new RagReranker.Scores(rank.scores(), rank.inputTokens()),
                                report.rerankMinimumScore());
                assertEquals(
                        expected.stream().map(Candidate::questionId).toList(),
                        actual.stream().map(e -> e.hit().document().questionId()).toList(),
                        r.query().id());
            }
        }
    }

    private static RagRetriever.Evidence evidence(Candidate c) {
        var doc =
                new RagRetriever.Document(
                        c.referenceNumber(), c.questionId(), c.chunkNumber(), "", "", null);
        var hit = new RagRetriever.Hit(doc, c.rankScore(), c.method());
        return new RagRetriever.Evidence(
                hit, 0, c.cosineSimilarity(), null, null, List.of(), c.keywordCoverage());
    }
}
