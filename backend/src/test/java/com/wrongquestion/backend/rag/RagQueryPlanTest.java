package com.wrongquestion.backend.rag;

import static com.wrongquestion.backend.rag.RagFactCheck.Decision.*;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

import java.util.*;

class RagQueryPlanTest {
    private List<String> split(String q) {
        return RagQueryPlan.split(q, true, null, false);
    }

    @Test
    void splitsOnlyBoundedStandaloneRequests() {
        var q = "A 的位宽是多少？B 怎么计算？";
        assertEquals(List.of("A 的位宽是多少？", "B 怎么计算？"), split(q));
        assertEquals(List.of(q), RagQueryPlan.split(q, false, null, false));
        assertEquals(List.of(q), RagQueryPlan.split(q, true, 1L, false));
        assertEquals(List.of(q), RagQueryPlan.split(q, true, null, true));
        assertEquals(3, split("表达式 `a?b:c` 是什么；$x,y$ 的值是多少？“问号？”怎么读？").size());
        for (var whole :
                List.of(
                        "快表是什么？它为什么快？",
                        "快表是什么？为什么？",
                        "如果缓存失效，如何查找？",
                        "第一是什么？第二是什么？第三是什么？第四是什么？",
                        "公式 $$a,b$$ 是什么？下一个问题是什么？",
                        "快表是什么？快表是什么？",
                        "这个语句（x 是什么？y 是谁？）怎么理解？")) {
            assertEquals(List.of(whole), split(whole), whole);
        }
    }

    private RagRetriever.Evidence hit(long id, long qid) {
        var doc = new RagRetriever.Document(id, qid, 0, "x", "", null);
        return new RagRetriever.Evidence(
                new RagRetriever.Hit(doc, 1, "RERANK"), 1, null, 1, null, List.of(), 1);
    }

    @Test
    void sharesBudgetAndKeepsReferencesAlignedAfterDeduplication() {
        var a = hit(1, 2);
        var b = hit(2, 2);
        var c = hit(3, 2);
        var d = hit(4, 3);
        var groups = List.of(List.of(a, b, c), List.of(d, a));
        var merged = RagQueryPlan.merge(groups, 6);
        assertEquals(List.of(a, d, b), merged.sources());
        assertEquals(List.of(List.of(0, 2), List.of(1, 0)), merged.indices());
        assertTrue(merged.covered());
        assertEquals(List.of(a, d), RagQueryPlan.merge(groups, 2).sources());
        var missing = RagQueryPlan.merge(List.of(List.of(a), List.of(d), List.of()), 1);
        assertFalse(missing.covered());
        assertEquals(List.of(2, 3), missing.missing());
    }

    private RagDtos.Source source(String ref) {
        return new RagDtos.Source(
                ref,
                1L,
                0,
                "",
                "",
                List.of(),
                "题目：均值是多少\n我的错误答案：7.5\n正确答案：5.5\n解析：总和除以数量\n错误原因：加错了",
                1,
                "RERANK",
                "",
                null,
                true,
                false);
    }

    private Optional<RagFactCheck.Decision> check(String draft) {
        var src = List.of(source("S1"));
        var review =
                RagFactCheck.review(
                        List.of("均值是多少？"),
                        new RagModelClient.Answer(draft, List.of("S1"), false, null, null),
                        src);
        return RagFactCheck.veto(review, List.of(List.of(0)), src);
    }

    @Test
    void filtersUncitedAndMistakeFieldsAndChecksGroupCoverage() {
        var src = List.of(source("S1"), source("S2"));
        var answer = new RagModelClient.Answer("5.5 [S1]", List.of("S1"), false, null, null);
        var review = RagFactCheck.review(List.of("均值是多少？", "中位数是多少？"), answer, src);
        assertEquals(1, review.evidence().size());
        assertFalse(review.evidence().getFirst().content().contains("7.5"));
        assertEquals(
                Optional.of(INCOMPLETE),
                RagFactCheck.veto(review, List.of(List.of(0), List.of(1)), src));
        assertTrue(
                RagFactCheck.review(List.of("我的错误答案是什么？"), answer, src)
                        .evidence()
                        .getFirst()
                        .content()
                        .contains("7.5"));
    }

    @Test
    void vetoesDamagedMathParrotsAndInventedNumbersBeforeCallingModel() {
        assertEquals(Optional.of(INVALID_FORMULA), check("均值为 $5.5 [S1]"));
        assertEquals(Optional.of(INVALID_FORMULA), check("均值为 $\frac{x}{y}$ [S1]"));
        assertEquals(Optional.of(INCOMPLETE), check("均值是多少？[S1]"));
        assertEquals(Optional.of(UNSUPPORTED), check("均值为 7.5 [S1]"));
        assertEquals(Optional.empty(), check("第1问 均值为 $5.5$ [S1]"));
    }
}
