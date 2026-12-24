package com.wrongquestion.backend.rag;

import static org.junit.jupiter.api.Assertions.*;

import com.wrongquestion.backend.ai.AiException;

import org.junit.jupiter.api.Test;

import java.util.*;

class RagRerankerTest {
    private static final List<RagRetriever.Evidence> POOL =
            new RagRetriever()
                    .explain(
                            "复习",
                            List.of(
                                    new RagRetriever.Document(1, 1, 0, "复习", "", null),
                                    new RagRetriever.Document(2, 2, 0, "复习", "", null),
                                    new RagRetriever.Document(3, 3, 0, "复习", "", null),
                                    new RagRetriever.Document(4, 4, 0, "指定题", "", null)),
                            null,
                            6,
                            .45,
                            4L)
                    .results();

    @Test
    void keepsFocusAndBoundaryAndUsesStableScoreOrder() {
        var ranks = new RagReranker.Scores(List.of(-7., -1., 3., 3.), 100L);
        assertEquals(
                List.of(POOL.get(0), POOL.get(2), POOL.get(3), POOL.get(1)),
                RagReranker.select(POOL, ranks, -1));
        assertEquals(List.of(POOL.getFirst()), RagReranker.select(POOL, ranks, 4));
    }

    @Test
    void noSubstituteWhenAllNonFocusedScoresAreLow() {
        assertTrue(
                RagReranker.select(
                                POOL.subList(1, 4),
                                new RagReranker.Scores(List.of(-3., -2., -1.01), null),
                                -1)
                        .isEmpty());
    }

    @Test
    void rejectsIncompleteAndNonFiniteScores() {
        assertThrows(
                AiException.class,
                () -> RagReranker.select(POOL, new RagReranker.Scores(List.of(1.), null), 0));
        assertThrows(AiException.class, () -> new RagReranker.Scores(List.of(Double.NaN), null));
        assertThrows(
                AiException.class, () -> new RagReranker.Scores(Arrays.asList(1., null), null));
    }

    @Test
    void optionalEndpointsAreOnlyForLocalUnauthenticatedSidecars() {
        assertTrue(properties("http://127.0.0.1:18141/v1").isLocalEndpointValid());
        assertTrue(properties("").isLocalEndpointValid());
        for (String url :
                List.of(
                        "https://example.com/v1",
                        "http://127.0.0.1:65536/v1",
                        "http://127.0.0.1:1234/v1?other",
                        "http://127.0.0.1:1234@other/v1"))
            assertFalse(properties(url).isLocalEndpointValid());
    }

    private static RagProperties properties(String local) {
        return new RagProperties(
                "chat", true, "emb", 1, 100, 100, 900, 100, 6, 4, 3, .45, null, null, null, true,
                true, "rank", -1, null, local, local, true, 256, false, false);
    }
}
