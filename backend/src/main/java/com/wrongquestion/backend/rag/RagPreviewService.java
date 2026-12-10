package com.wrongquestion.backend.rag;

import com.wrongquestion.backend.ai.AiException;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;

/** Latest source text only: no index writes, task creation, model HTTP or quota reservation. */
@Service
public class RagPreviewService {
    private final RagIndexService index;
    private final RagRetriever retriever;
    private final RagProperties config;

    public RagPreviewService(RagIndexService index, RagRetriever retriever, RagProperties config) {
        this.index = index;
        this.retriever = retriever;
        this.config = config;
    }

    @Transactional(readOnly = true)
    public RagDtos.Preview preview(RagDtos.PreviewInput input) {
        long start = System.nanoTime();
        if (input.question() == null
                || input.question().isBlank()
                || input.question().length() > 2000)
            throw new AiException("RAG_INVALID_QUESTION", "请输入 1～2000 字的问题", 400);
        int topK = input.topK() == null ? config.topK() : input.topK();
        if (topK < 1 || topK > 8) throw new AiException("RAG_INVALID_TOP_K", "最多查看的片段数应为 1～8", 400);
        var questions = index.questions(input.rootId(), input.reviewStatus());
        Map<Long, RagIndexService.Question> byId = new HashMap<>();
        questions.forEach(q -> byId.put(q.id(), q));
        if (input.focusQuestionId() != null && !byId.containsKey(input.focusQuestionId()))
            throw new AiException("RAG_FOCUS_NOT_FOUND", "指定错题不存在或不在当前范围内", 400);
        List<RagRetriever.Document> documents = new ArrayList<>();
        for (var q : questions) {
            int number = 0;
            for (var chunk : index.split(q.text())) {
                if (documents.size() >= config.maxChunks())
                    throw new AiException("RAG_CHUNK_LIMIT", "当前范围片段过多，请缩小科目范围", 413);
                documents.add(
                        new RagRetriever.Document(
                                documents.size() + 1L, q.id(), number++, chunk, q.hash(), null));
            }
        }
        var explanation =
                retriever.explain(
                        input.question().strip(),
                        documents,
                        null,
                        topK,
                        config.minimumSimilarity(),
                        input.focusQuestionId());
        var hits =
                explanation.results().stream()
                        .map(
                                e -> {
                                    var d = e.hit().document();
                                    var q = byId.get(d.questionId());
                                    return new RagDtos.PreviewHit(
                                            q.id(),
                                            d.chunkNumber(),
                                            q.subject(),
                                            q.knowledge(),
                                            d.content(),
                                            e.keywordScore(),
                                            e.hit().score(),
                                            e.keywordRank(),
                                            e.matchedTerms(),
                                            "FOCUS".equals(e.hit().method()));
                                })
                        .toList();
        return new RagDtos.Preview(
                input.question().strip(),
                topK,
                questions.size(),
                documents.size(),
                explanation.keywordCandidateCount(),
                explanation.queryTerms(),
                hits,
                (System.nanoTime() - start) / 1_000_000,
                List.of(
                        "仅预览当前输入的关键词检索，不包含上一问题、语义检索或模型回答。",
                        "分数用于排序，不代表答案正确率；指定错题可能因固定范围入选而没有命中词。"));
    }
}
