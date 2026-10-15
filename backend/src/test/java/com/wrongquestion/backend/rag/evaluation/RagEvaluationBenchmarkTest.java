package com.wrongquestion.backend.rag.evaluation;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

import tools.jackson.databind.ObjectMapper;

import java.nio.charset.StandardCharsets;
import java.nio.file.*;

class RagEvaluationBenchmarkTest {
    @Test
    void evaluatesTheLabeledCorpusUsingProductionRetrievalAndWritesAnAuditableReport()
            throws Exception {
        Path data =
                Path.of(System.getProperty("rag.eval.dataset", "../evaluation/rag/dataset.json"));
        Path output = Path.of(System.getProperty("rag.eval.output", "target/rag-evaluation"));
        var settings =
                new RagEvaluation.Settings(
                        Integer.getInteger("rag.eval.topK", 5),
                        Integer.getInteger("rag.eval.chunkSize", 900),
                        Integer.getInteger("rag.eval.chunkOverlap", 100));
        var report =
                new RagEvaluation()
                        .evaluate(RagEvaluation.read(data), settings, RagEvaluation.sha(data));
        String comparison = null;
        if (System.getProperty("rag.eval.compare") != null) {
            var baseline =
                    new ObjectMapper()
                            .readValue(
                                    Files.readString(
                                            Path.of(System.getProperty("rag.eval.compare")),
                                            StandardCharsets.UTF_8),
                                    RagEvaluation.Report.class);
            comparison = RagEvaluation.compare(baseline, report);
        }
        RagEvaluation.write(report, output);
        if (comparison != null)
            Files.writeString(output.resolve("comparison.md"), comparison, StandardCharsets.UTF_8);
        assertEquals(2, report.bySplit().size());
        assertEquals("KEYWORD_ONLY", report.mode());
        if (Boolean.getBoolean("rag.eval.verify")) {
            assertEquals(5, settings.topK(), "基线门槛仅适用于 K=5");
            for (var entry : report.bySplit().entrySet()) {
                var m = entry.getValue();
                assertNotNull(m.hitAtK(), entry.getKey() + " 缺少有资料问题");
                assertTrue(m.hitAtK() >= .70, entry.getKey() + " Hit@5 低于 0.70");
                assertTrue(m.recallAtK() >= .65, entry.getKey() + " Recall@5 低于 0.65");
            }
        }
        System.out.println("RAG 离线评测报告：" + output.toAbsolutePath().normalize());
    }
}
