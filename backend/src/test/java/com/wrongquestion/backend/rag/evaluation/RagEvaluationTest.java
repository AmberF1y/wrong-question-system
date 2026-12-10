package com.wrongquestion.backend.rag.evaluation;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

import java.util.*;

class RagEvaluationTest {
    @Test
    void datasetFingerprintSurvivesWindowsLineEndingsAndUtf8Bom(
            @org.junit.jupiter.api.io.TempDir java.nio.file.Path directory) throws Exception {
        var text =
                java.nio.file.Files.readString(
                        java.nio.file.Path.of("../evaluation/rag/dataset.json"));
        var lf = directory.resolve("lf.json");
        var windows = directory.resolve("windows.json");
        java.nio.file.Files.writeString(lf, text);
        java.nio.file.Files.writeString(
                windows, "\uFEFF" + text.replace("\r\n", "\n").replace("\n", "\r\n"));
        assertEquals(RagEvaluation.sha(lf), RagEvaluation.sha(windows));
        assertEquals(RagEvaluation.read(lf), RagEvaluation.read(windows));
    }

    @Test
    void precisionPenalizesExtraSourcesAndEmptyPositiveResults() {
        var result = RagEvaluation.score(query(List.of(2L)), List.of(rank(1), rank(2), rank(3)));
        assertEquals(1, result.recall());
        assertEquals(1.0 / 3, result.precision(), 1e-12);
        var empty = RagEvaluation.score(query(List.of(2L)), List.of());
        assertEquals(0, empty.precision());
        assertEquals(1.0 / 6, RagEvaluation.metrics(List.of(result, empty)).precisionAtK(), 1e-12);
    }

    @Test
    void comparisonRequiresIdenticalDatasetAndShowsConfigurationTradeoffs() {
        var data =
                new RagEvaluation.Dataset(
                        1,
                        "样例",
                        "自编",
                        List.of(new RagEvaluation.Document(1, "408", "ACTIVE", "链表反转")),
                        List.of(
                                new RagEvaluation.Query(
                                        "d",
                                        "development",
                                        "直接",
                                        "链表",
                                        null,
                                        null,
                                        null,
                                        List.of(1L)),
                                new RagEvaluation.Query(
                                        "h",
                                        "holdout",
                                        "无资料",
                                        "quantumxyz",
                                        null,
                                        null,
                                        null,
                                        List.of())));
        var evaluator = new RagEvaluation();
        var baseline =
                evaluator.evaluate(data, new RagEvaluation.Settings(5, 900, 100), "hash-one");
        var current = evaluator.evaluate(data, new RagEvaluation.Settings(1, 900, 100), "hash-one");
        assertTrue(RagEvaluation.compare(baseline, current).contains("Δ Precision@K"));
        var different =
                evaluator.evaluate(data, new RagEvaluation.Settings(1, 900, 100), "hash-two");
        assertThrows(
                IllegalArgumentException.class, () -> RagEvaluation.compare(baseline, different));
    }

    private RagEvaluation.Query query(List<Long> relevant) {
        return new RagEvaluation.Query("q", "development", "测试", "查找", null, null, null, relevant);
    }

    private RagEvaluation.Ranked rank(long id) {
        return new RagEvaluation.Ranked(id, 0, 1, .01, List.of("查找"));
    }

    @Test
    void calculatesQuestionLevelRecallAndReciprocalRankWithoutCountingDuplicateChunks() {
        var result =
                RagEvaluation.score(query(List.of(2L, 3L)), List.of(rank(1), rank(1), rank(2)));
        assertEquals(List.of(1L, 2L), result.retrievedQuestionIds());
        assertEquals(.5, result.recall());
        assertEquals(.5, result.reciprocalRank());
        assertTrue(result.hit());
        assertFalse(result.falsePositive());
    }

    @Test
    void keepsNoEvidenceCasesOutOfPositiveMetricDenominators() {
        var missed = RagEvaluation.score(query(List.of(1L)), List.of());
        var found = RagEvaluation.score(query(List.of(1L)), List.of(rank(1)));
        var falsePositive = RagEvaluation.score(query(List.of()), List.of(rank(2)));
        var empty = RagEvaluation.score(query(List.of()), List.of());
        var m = RagEvaluation.metrics(List.of(missed, found, falsePositive, empty));
        assertEquals(.5, m.hitAtK());
        assertEquals(.5, m.recallAtK());
        assertEquals(.5, m.mrrAtK());
        assertEquals(.5, m.noEvidenceFalsePositiveRate());
        assertNull(RagEvaluation.metrics(List.of(empty)).recallAtK());
        assertNull(RagEvaluation.metrics(List.of(found)).noEvidenceFalsePositiveRate());
        assertNull(RagEvaluation.metrics(List.of()).hitAtK());
    }

    @Test
    void rejectsUnlabeledOutOfScopeAndDuplicateSources() {
        var doc = new RagEvaluation.Document(1, "408", "ACTIVE", "链表反转");
        var valid =
                new RagEvaluation.Query("h", "holdout", "直接", "链表", "408", null, null, List.of(1L));
        var dev =
                new RagEvaluation.Query(
                        "d", "development", "直接", "链表", null, null, null, List.of(1L));
        assertDoesNotThrow(
                () ->
                        RagEvaluation.validate(
                                new RagEvaluation.Dataset(
                                        1, "样例", "自编", List.of(doc), List.of(dev, valid))));
        for (var invalid :
                List.of(
                        new RagEvaluation.Query(
                                "h", "holdout", "直接", "链表", "数学", null, null, List.of(1L)),
                        new RagEvaluation.Query(
                                "h", "holdout", "直接", "链表", null, null, null, List.of(1L, 1L)),
                        new RagEvaluation.Query(
                                "h", "holdout", "直接", "链表", null, null, null, null))) {
            assertThrows(
                    IllegalArgumentException.class,
                    () ->
                            RagEvaluation.validate(
                                    new RagEvaluation.Dataset(
                                            1, "样例", "自编", List.of(doc), List.of(dev, invalid))));
        }
        assertThrows(IllegalArgumentException.class, () -> new RagEvaluation.Settings(9, 900, 100));
    }
}
