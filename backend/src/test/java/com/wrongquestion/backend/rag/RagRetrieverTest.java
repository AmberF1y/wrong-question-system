package com.wrongquestion.backend.rag;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

import java.util.*;

class RagRetrieverTest {
    private final RagRetriever retriever = new RagRetriever();

    private RagRetriever.Document doc(long id, long question, String content, double[] vector) {
        return new RagRetriever.Document(id, question, 0, content, "hash", vector);
    }

    @Test
    void findsChineseBigramsAndLatinCodeTerms() {
        assertTrue(
                retriever
                        .tokenize("二分查找的 left_bound")
                        .containsAll(List.of("二分", "分查", "查找", "left_bound")));
    }

    @Test
    void lexicalResultsAreRankedAndUnrelatedDocumentsAreExcluded() {
        var result =
                retriever.retrieve(
                        "二分查找边界",
                        List.of(doc(1, 1, "二分查找边界 off by one", null), doc(2, 2, "操作系统页表内存", null)),
                        null,
                        6,
                        .45,
                        null);
        assertEquals(List.of(1L), result.stream().map(h -> h.document().questionId()).toList());
    }

    @Test
    void semanticRetrievalCanFindALexicallyUnrelatedDocument() {
        var result =
                retriever.retrieve(
                        "boundary",
                        List.of(
                                doc(1, 1, "二分查找", new double[] {1, 0}),
                                doc(2, 2, "数据库", new double[] {0, 1})),
                        new double[] {1, 0},
                        6,
                        .45,
                        null);
        assertEquals("SEMANTIC", result.getFirst().method());
        assertEquals(1, result.size());
    }

    @Test
    void combinesRanksFromBothChannels() {
        var result =
                retriever.retrieve(
                        "边界",
                        List.of(doc(1, 1, "边界", new double[] {1, 0})),
                        new double[] {1, 0},
                        6,
                        .45,
                        null);
        assertEquals("HYBRID", result.getFirst().method());
        assertEquals(2.0 / 61, result.getFirst().score(), 1e-10);
    }

    @Test
    void limitsEachQuestionToTwoChunksAndUsesStableTies() {
        var docs =
                List.of(
                        doc(1, 1, "边界", null),
                        doc(2, 1, "边界", null),
                        doc(3, 1, "边界", null),
                        doc(4, 2, "边界", null));
        var a = retriever.retrieve("边界", docs, null, 6, .45, null);
        assertEquals(3, a.size());
        assertEquals(a, retriever.retrieve("边界", docs, null, 6, .45, null));
    }

    @Test
    void rejectsWrongDimensionsAndZeroVectors() {
        assertEquals(-1, retriever.cosine(new double[] {1}, new double[] {1, 2}));
        assertEquals(-1, retriever.cosine(new double[] {0}, new double[] {1}));
    }

    @Test
    void explicitlyFocusedQuestionIsIncludedWithoutLexicalOverlap() {
        var result =
                retriever.retrieve("说明这道题", List.of(doc(1, 42, "递归出口", null)), null, 6, .45, 42L);
        assertEquals("FOCUS", result.getFirst().method());
    }

    @Test
    void noEvidenceMeansAnEmptyResult() {
        assertTrue(
                retriever
                        .retrieve(
                                "quantumxyz", List.of(doc(1, 1, "二分查找", null)), null, 6, .45, null)
                        .isEmpty());
    }

    @Test
    void explanationUsesExactlyTheSameHitsAndShowsBothRankingContributions() {
        var docs = List.of(doc(3, 12, "链表反转 next", new double[] {1, 0}));
        var detail = retriever.explain("链表反转 next", docs, new double[] {1, 0}, 5, .45, null);
        assertEquals(
                retriever.retrieve("链表反转 next", docs, new double[] {1, 0}, 5, .45, null),
                detail.results().stream().map(RagRetriever.Evidence::hit).toList());
        var evidence = detail.results().getFirst();
        assertTrue(evidence.keywordScore() > 0);
        assertEquals(1, evidence.keywordRank());
        assertEquals(1, evidence.semanticRank());
        assertEquals(1d, evidence.cosineSimilarity(), 1e-12);
        assertTrue(evidence.matchedTerms().containsAll(List.of("链表", "反转", "next")));
        assertEquals(1, detail.keywordCandidateCount());
    }

    @Test
    void tiedRankingSurvivesIndexRebuildWithDifferentChunkIdsAndInputOrder() {
        var before = List.of(doc(10, 1, "边界", null), doc(20, 2, "边界", null));
        var after = List.of(doc(1, 2, "边界", null), doc(99, 1, "边界", null));
        assertEquals(
                retriever.retrieve("边界", before, null, 5, .45, null).stream()
                        .map(h -> h.document().questionId())
                        .toList(),
                retriever.retrieve("边界", after, null, 5, .45, null).stream()
                        .map(h -> h.document().questionId())
                        .toList());
    }

    @Test
    void focusDoesNotPretendThereWasAKeywordMatch() {
        var e =
                retriever
                        .explain("quantumxyz", List.of(doc(1, 42, "递归出口", null)), null, 5, .45, 42L)
                        .results()
                        .getFirst();
        assertEquals("FOCUS", e.hit().method());
        assertEquals(0, e.keywordScore());
        assertNull(e.keywordRank());
        assertTrue(e.matchedTerms().isEmpty());
    }

    @Test
    void evidenceGateRemovesGenericMatchesAndStillAllowsStrongSemanticMatches() {
        var docs =
                List.of(
                        doc(1, 1, "Java SQL 索引", new double[] {.56, Math.sqrt(1 - .56 * .56)}),
                        doc(2, 2, "JNI 调用阻塞平台线程", new double[] {.80, .60}),
                        doc(3, 3, "Java 事务", null));
        var baseline =
                retriever.retrieve(
                        "Java 虚拟线程 carrier pinning JNI", docs, new double[] {1, 0}, 6, .45, null);
        assertEquals(3, baseline.size());
        var optimized =
                retriever.retrieve(
                        "Java 虚拟线程 carrier pinning JNI",
                        docs,
                        new double[] {1, 0},
                        6,
                        .45,
                        null,
                        true);
        assertEquals(List.of(2L), optimized.stream().map(h -> h.document().questionId()).toList());
    }

    @Test
    void evidenceGateRetainsStrongKeywordMatchesWithoutVectorsAndExplicitFocus() {
        var docs = List.of(doc(1, 1, "链表反转先保存后继", null), doc(2, 2, "无关材料", null));
        var filtered = retriever.retrieve("链表反转", docs, null, 6, .45, 2L, true);
        assertEquals(
                List.of(2L, 1L), filtered.stream().map(h -> h.document().questionId()).toList());
        assertEquals("FOCUS", filtered.getFirst().method());
        assertTrue(
                retriever.retrieve("不相关的问题 quantumxyz", docs, null, 6, .45, null, true).isEmpty());
    }

    @Test
    void cosineHandlesHugeAndTinyFiniteVectorsAndRejectsNonFiniteValues() {
        assertEquals(
                1,
                retriever.cosine(new double[] {1e300, 1e300}, new double[] {1e300, 1e300}),
                1e-12);
        assertEquals(
                1,
                retriever.cosine(new double[] {1e-300, 1e-300}, new double[] {1e-300, 1e-300}),
                1e-12);
        assertEquals(0, retriever.cosine(new double[] {1e300, 0}, new double[] {0, 1e-300}), 1e-12);
        assertEquals(-1, retriever.cosine(new double[] {Double.NaN}, new double[] {1}));
        assertEquals(
                -1, retriever.cosine(new double[] {1}, new double[] {Double.POSITIVE_INFINITY}));
        assertThrows(
                IllegalArgumentException.class,
                () -> retriever.retrieve("a", List.of(), null, 0, .45, null));
    }
}
