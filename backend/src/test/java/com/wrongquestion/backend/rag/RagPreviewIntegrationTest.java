package com.wrongquestion.backend.rag;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.wrongquestion.backend.knowledge.entity.KnowledgePoint;
import com.wrongquestion.backend.knowledge.repository.KnowledgePointRepository;
import com.wrongquestion.backend.question.dto.CreateQuestionRequest;
import com.wrongquestion.backend.question.dto.UpdateQuestionRequest;
import com.wrongquestion.backend.question.service.QuestionService;

import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

import tools.jackson.databind.ObjectMapper;

import java.util.*;

@SpringBootTest
@AutoConfigureMockMvc
class RagPreviewIntegrationTest {
    @Autowired RagPreviewService preview;
    @Autowired KnowledgePointRepository knowledge;
    @Autowired QuestionService questions;
    @Autowired JdbcTemplate db;
    @Autowired MockMvc mvc;
    private final ObjectMapper json = new ObjectMapper();

    private Map<String, Long> footprint() {
        Map<String, Long> values = new TreeMap<>();
        for (String table :
                List.of(
                        "rag_chunk",
                        "rag_session",
                        "rag_request",
                        "rag_call_record",
                        "ai_daily_usage"))
            values.put(table, db.queryForObject("SELECT COUNT(*) FROM " + table, Long.class));
        values.put(
                "quota",
                db.queryForObject(
                        "SELECT COALESCE(SUM(call_count),0) FROM ai_daily_usage", Long.class));
        return values;
    }

    @Test
    void previewsLatestTextWithScopeAndFocusWithoutCreatingIndexTasksOrCalls() {
        var root = knowledge.saveAndFlush(new KnowledgePoint("检索预览-" + UUID.randomUUID(), null));
        var q =
                questions.create(
                        new CreateQuestionRequest(
                                "链表反转 next",
                                "覆盖 next",
                                "先保存 next",
                                "时间复杂度 $O(n)$",
                                "指针丢失",
                                List.of(root.getId())));
        try {
            var before = footprint();
            var result =
                    preview.preview(
                            new RagDtos.PreviewInput("链表反转", root.getId(), "ACTIVE", null, 5));
            assertEquals(1, result.questionCount());
            assertEquals(q.id(), result.hits().getFirst().questionId());
            assertTrue(result.hits().getFirst().matchedTerms().contains("链表"));
            assertTrue(result.hits().getFirst().excerpt().contains("$O(n)$"));
            assertEquals(before, footprint());
            questions.update(
                    q.id(),
                    new UpdateQuestionRequest(
                            "二分查找更新题干", "旧区间", "检查区间", "更新的边界说明", "条件错误", List.of(root.getId())));
            var updated =
                    preview.preview(new RagDtos.PreviewInput("二分查找", root.getId(), null, null, 5));
            assertTrue(updated.hits().getFirst().excerpt().contains("更新题干"));
            assertTrue(
                    preview.preview(
                                    new RagDtos.PreviewInput(
                                            "quantumxyz", root.getId(), null, null, 5))
                            .hits()
                            .isEmpty());
            var fixed =
                    preview.preview(
                                    new RagDtos.PreviewInput(
                                            "quantumxyz", root.getId(), null, q.id(), 5))
                            .hits()
                            .getFirst();
            assertTrue(fixed.focused());
            assertNull(fixed.keywordRank());
            assertTrue(fixed.matchedTerms().isEmpty());
            assertTrue(
                    preview.preview(
                                    new RagDtos.PreviewInput(
                                            "二分查找", root.getId(), "MASTERED", null, 5))
                            .hits()
                            .isEmpty());
            assertEquals(before, footprint());
            var input = new RagDtos.PreviewInput("二分查找", root.getId(), "MASTERED", q.id(), 5);
            assertThrows(
                    com.wrongquestion.backend.ai.AiException.class, () -> preview.preview(input));
        } finally {
            questions.delete(q.id());
            knowledge.deleteById(root.getId());
        }
    }

    @Test
    void endpointValidatesBoundsAndReturnsNoKeywordsForEmptyCorpus() throws Exception {
        for (var input :
                List.of(
                        new RagDtos.PreviewInput(" ", null, null, null, 5),
                        new RagDtos.PreviewInput("边界", null, null, null, 0),
                        new RagDtos.PreviewInput("边界", null, null, null, 9),
                        new RagDtos.PreviewInput("边界", -1L, null, null, 5),
                        new RagDtos.PreviewInput("x".repeat(2001), null, null, null, 5),
                        new RagDtos.PreviewInput("边界", null, "INVALID", null, 5)))
            mvc.perform(
                            post("/api/rag/retrieval/preview")
                                    .contentType("application/json")
                                    .content(json.writeValueAsString(input)))
                    .andExpect(status().isBadRequest());
        var root = knowledge.saveAndFlush(new KnowledgePoint("空预览-" + UUID.randomUUID(), null));
        try {
            mvc.perform(
                            post("/api/rag/retrieval/preview")
                                    .contentType("application/json")
                                    .content(
                                            json.writeValueAsString(
                                                    new RagDtos.PreviewInput(
                                                            "链表", root.getId(), null, null, null))))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.questionCount").value(0))
                    .andExpect(jsonPath("$.hits").isEmpty())
                    .andExpect(jsonPath("$.topK").value(6))
                    .andExpect(jsonPath("$.queryTerms[0]").value("链表"));
        } finally {
            knowledge.deleteById(root.getId());
        }
    }
}
