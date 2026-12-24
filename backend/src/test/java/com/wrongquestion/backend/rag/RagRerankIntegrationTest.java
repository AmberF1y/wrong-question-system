package com.wrongquestion.backend.rag;

import static org.junit.jupiter.api.Assertions.*;

import com.sun.net.httpserver.HttpServer;
import com.wrongquestion.backend.ai.*;
import com.wrongquestion.backend.knowledge.entity.KnowledgePoint;
import com.wrongquestion.backend.knowledge.repository.KnowledgePointRepository;
import com.wrongquestion.backend.question.dto.CreateQuestionRequest;
import com.wrongquestion.backend.question.service.QuestionService;

import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import tools.jackson.databind.ObjectMapper;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.*;
import java.util.*;
import java.util.concurrent.atomic.*;

@SpringBootTest(
        properties = {
            "app.ai.mode=compatible",
            "app.ai.api-key=primary-only",
            "app.rag.rerank-enabled=true",
            "app.rag.rerank-model=bge-test",
            "app.rag.rerank-minimum-score=-1",
            "app.rag.rerank-price-per-million=2",
            "app.rag.grounded-answer-enabled=true",
            "app.rag.max-answer-tokens=256"
        })
class RagRerankIntegrationTest {
    private static final ObjectMapper JSON = new ObjectMapper();
    private static final AtomicReference<String> RANK_RESPONSE = new AtomicReference<>();
    private static final AtomicReference<String> RANK_REQUEST = new AtomicReference<>();
    private static final AtomicReference<String> CHAT_REQUEST = new AtomicReference<>();
    private static final AtomicReference<String> AUTH = new AtomicReference<>();
    private static final HttpServer SERVER = server();

    private static HttpServer server() {
        try {
            var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            server.createContext(
                    "/v1/",
                    exchange -> {
                        String body =
                                new String(
                                        exchange.getRequestBody().readAllBytes(),
                                        StandardCharsets.UTF_8);
                        String response;
                        if (exchange.getRequestURI().getPath().equals("/v1/rerank")) {
                            AUTH.set(exchange.getRequestHeaders().getFirst("Authorization"));
                            RANK_REQUEST.set(body);
                            response = RANK_RESPONSE.get();
                        } else {
                            CHAT_REQUEST.set(body);
                            response =
                                    JSON.writeValueAsString(
                                            Map.of(
                                                    "choices",
                                                    List.of(
                                                            Map.of(
                                                                    "message",
                                                                    Map.of(
                                                                            "content",
                                                                            "{\"answer\":\"查页表。[S1]\",\"citations\":[\"S1\"],\"insufficientEvidence\":false}")))));
                        }
                        byte[] bytes = response.getBytes(StandardCharsets.UTF_8);
                        exchange.sendResponseHeaders(200, bytes.length);
                        exchange.getResponseBody().write(bytes);
                        exchange.close();
                    });
            server.start();
            return server;
        } catch (Exception e) {
            throw new ExceptionInInitializerError(e);
        }
    }

    @DynamicPropertySource
    static void endpoints(DynamicPropertyRegistry r) {
        String url = "http://127.0.0.1:" + SERVER.getAddress().getPort() + "/v1";
        r.add("app.ai.base-url", () -> url);
        r.add("app.rag.local-rerank-url", () -> url);
    }

    @AfterAll
    static void stopFixture() {
        SERVER.stop(0);
    }

    @Autowired RagService service;
    @Autowired RagModelClient model;
    @Autowired QuestionService questions;
    @Autowired KnowledgePointRepository knowledge;
    @Autowired JdbcTemplate db;
    @Autowired Clock clock;
    private final List<Long> ids = new ArrayList<>();
    private final UUID session = UUID.randomUUID();
    private long root;
    private int previous;
    private LocalDate day;

    @BeforeEach
    void setup() {
        assertEquals(
                "wrong_question_system_test", db.queryForObject("SELECT DATABASE()", String.class));
        day = LocalDate.now(clock);
        previous = service.configuration().callsToday();
        db.update("DELETE FROM ai_daily_usage WHERE business_date=?", day);
        root = knowledge.saveAndFlush(new KnowledgePoint("重排测试" + UUID.randomUUID(), null)).getId();
        for (String title : List.of("快表查找", "快表缓存")) {
            ids.add(
                    questions
                            .create(
                                    new CreateQuestionRequest(
                                            title, "丢失的误答", "查页表", "核对页表", "误解页状态", List.of(root)))
                            .id());
        }
        service.createSession(session);
        RANK_REQUEST.set(null);
        CHAT_REQUEST.set(null);
        AUTH.set("unset");
        RANK_RESPONSE.set(
                """
{"results":[{"index":1,"relevance_score":4.0},{"index":0,"relevance_score":-3.0}],"usage":{"total_tokens":100}}
""");
    }

    @AfterEach
    void cleanup() {
        db.update("DELETE FROM rag_session WHERE id=?", session.toString());
        ids.forEach(questions::delete);
        knowledge.deleteById(root);
        db.update(
                "INSERT INTO ai_daily_usage(business_date,call_count) VALUES (?,?) ON DUPLICATE KEY"
                        + " UPDATE call_count=?",
                day,
                previous,
                previous);
    }

    private RagDtos.Request run(String query) {
        var id = UUID.randomUUID();
        service.ask(id, session, new RagDtos.Ask(query, root, null, null, false));
        assertTrue(service.executeNext());
        return service.get(id);
    }

    @Test
    void reranksByIndexRenumbersSourcesAndChargesTheSharedLedger() {
        var request = run("快表");
        assertEquals("GENERATED", request.answerType());
        assertEquals("RERANK", request.retrievalMethod());
        assertNull(AUTH.get());
        var sent = JSON.readTree(RANK_REQUEST.get());
        assertEquals("bge-test", sent.path("model").asText());
        assertEquals(2, sent.path("top_n").asInt());
        assertEquals(1, request.sources().size());
        assertEquals(
                sent.path("documents").get(1).asText(), request.sources().getFirst().excerpt());
        assertEquals("S1", request.sources().getFirst().reference());
        assertFalse(CHAT_REQUEST.get().contains("丢失的误答"));
        assertFalse(CHAT_REQUEST.get().contains("示例场馆"));
        assertEquals(256, JSON.readTree(CHAT_REQUEST.get()).path("max_tokens").asInt());
        assertEquals(2, service.configuration().callsToday());
        var rank = service.calls(UUID.fromString(request.id())).getLast();
        assertEquals("bge-test", rank.model());
        assertEquals(100L, rank.inputTokens());
        assertEquals(0, rank.estimatedCost().compareTo(new java.math.BigDecimal("0.0002")));
        assertEquals(
                "RERANK",
                db.queryForObject(
                        "SELECT purpose FROM rag_call_record WHERE request_id=? AND attempt=1",
                        String.class,
                        request.id()));
        var invalid = "{\"answer\":\"[S1]\",\"citations\":[\"S1\"],\"insufficientEvidence\":false}";
        assertThrows(
                AiException.class, () -> model.parseAnswer(invalid, request.sources(), 12L, 4L));
    }

    @Test
    void keepsOriginalMistakesWhenAskingAboutThem() {
        assertEquals("GENERATED", run("快表这道题我的错误答案是什么").answerType());
        assertTrue(CHAT_REQUEST.get().contains("丢失的误答"));
    }

    @Test
    void refusesLowEvidenceWithoutSpendingOnChat() {
        RANK_RESPONSE.set(
                """
                {"results":[{"index":0,"relevance_score":-5},{"index":1,"relevance_score":-2}]}
                """);
        var request = run("快表");
        assertEquals("NO_EVIDENCE", request.answerType());
        assertTrue(request.sources().isEmpty());
        assertNull(CHAT_REQUEST.get());
        assertEquals(1, service.configuration().callsToday());
    }

    @Test
    void malformedRanksKeepOnlyOriginalSourcesAndRecordFailedUsage() {
        RANK_RESPONSE.set(
                """
{"results":[{"index":0,"relevance_score":7},{"index":0,"relevance_score":6}],"usage":{"prompt_tokens":33}}
""");
        var request = run("快表");
        assertEquals("RETRIEVAL_ONLY", request.answerType());
        assertEquals(2, request.sources().size());
        assertTrue(request.warnings().getFirst().contains("重排未完成"));
        assertNull(CHAT_REQUEST.get());
        var call = service.calls(UUID.fromString(request.id())).getFirst();
        assertEquals("FAILED", call.status());
        assertEquals(33L, call.inputTokens());
        assertEquals("RAG_INVALID_OUTPUT", call.errorCode());
    }

    @Test
    void noCandidateSkipsBothRemoteCalls() {
        assertEquals("NO_EVIDENCE", run("qxyzzy").answerType());
        assertNull(RANK_REQUEST.get());
        assertNull(CHAT_REQUEST.get());
        assertEquals(0, service.configuration().callsToday());
    }

    @Test
    void quotaExhaustionStopsAtRerankingAndDoesNotTryToChat() {
        db.update("INSERT INTO ai_daily_usage(business_date,call_count) VALUES (?,20)", day);
        var request = run("快表");
        assertEquals("FAILED", request.status());
        assertEquals("AI_DAILY_LIMIT", request.errorCode());
        assertNull(RANK_REQUEST.get());
        assertNull(CHAT_REQUEST.get());
        assertTrue(service.calls(UUID.fromString(request.id())).isEmpty());
    }
}
