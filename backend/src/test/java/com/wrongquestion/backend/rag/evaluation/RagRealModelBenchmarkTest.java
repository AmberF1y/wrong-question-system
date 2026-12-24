package com.wrongquestion.backend.rag.evaluation;

import static org.junit.jupiter.api.Assertions.*;

import static java.nio.charset.StandardCharsets.UTF_8;

import com.wrongquestion.backend.ai.AiException;
import com.wrongquestion.backend.ai.AiProperties;
import com.wrongquestion.backend.ai.AiVisionClient;
import com.wrongquestion.backend.rag.RagChunker;
import com.wrongquestion.backend.rag.RagDtos;
import com.wrongquestion.backend.rag.RagModelClient;
import com.wrongquestion.backend.rag.RagProperties;
import com.wrongquestion.backend.rag.RagReranker;
import com.wrongquestion.backend.rag.RagRetriever;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

import tools.jackson.databind.ObjectMapper;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.*;

/** Opt-in evaluation of production chunking, retrieval and model client on public fixture text. */
@EnabledIfSystemProperty(named = "rag.real.eval", matches = "true")
class RagRealModelBenchmarkTest {
    private static final int TOP_K = 6;
    private static final int CHUNK_SIZE = 900;
    private static final int OVERLAP = 100;
    private static final double MIN_SIMILARITY = .45;
    private static final int EMBEDDING_BATCH = 4;
    private static final int TIMEOUT_SECONDS = 120;
    private final ObjectMapper json = new ObjectMapper();
    private final RagRetriever retriever = new RagRetriever();

    record Check(long questionId, String anchor, String expected) {}

    record Query(
            String id,
            String split,
            String category,
            String question,
            String subject,
            String reviewStatus,
            Long focusQuestionId,
            List<Check> checks) {}

    record Questions(
            int version,
            String name,
            String corpusSha256,
            String labelProvenance,
            List<Query> queries) {}

    record Chunk(long questionId, int number, String text) {}

    record Input(
            String corpusSha256,
            String queriesSha256,
            String embeddingModel,
            String embeddingArtifact,
            String split,
            int chunkSize,
            int overlap,
            int dimensions,
            Long embeddingInputTokens,
            int embeddingCalls,
            long embeddingMillis,
            List<double[]> chunks,
            Map<String, double[]> queries) {}

    record Candidate(
            int referenceNumber,
            long questionId,
            int chunkNumber,
            String method,
            double keywordCoverage,
            Double cosineSimilarity,
            double rankScore) {}

    record Scores(
            List<Candidate> candidates, int relevantQuestionsFound, int evidenceChecksFound) {}

    record Generation(
            String status,
            String answer,
            List<String> citations,
            String errorCode,
            Long inputTokens,
            Long outputTokens,
            long millis) {}

    record Rerank(List<Candidate> pool, List<Double> scores, Long inputTokens, long millis) {}

    record Result(
            Query query,
            Map<RagRetriever.Channels, Scores> retrieval,
            List<RagRetriever.Diagnostic> diagnostics,
            Rerank rerank,
            Generation generation) {}

    record Report(
            String version,
            String createdAt,
            String split,
            String corpusSha256,
            String queriesSha256,
            String embeddingInputSha256,
            String embeddingModel,
            String embeddingArtifact,
            String chatModel,
            String chatArtifact,
            String runtime,
            int topK,
            int chunkSize,
            int overlap,
            double minimumSimilarity,
            int dimensions,
            boolean generatesAnswers,
            boolean evidenceGateEnabled,
            String rerankModel,
            String rerankArtifact,
            Double rerankMinimumScore,
            boolean groundedAnswerEnabled,
            int maxAnswerTokens,
            long embeddingMillis,
            Long embeddingInputTokens,
            int embeddingCalls,
            List<Result> results) {}

    @Test
    void evaluate() throws Exception {
        Path corpusPath = Path.of(property("corpus", "../evaluation/rag/dataset.json"));
        Path queryPath = Path.of(property("queries", "../evaluation/rag/real/queries-v1.json"));
        Path output = Path.of(requiredProperty("output"));
        String split = property("split", "development");
        assertTrue(Set.of("development", "holdout").contains(split), "未知的数据划分");
        var corpus = RagEvaluation.read(corpusPath);
        var questions = json.readValue(Files.readString(queryPath, UTF_8), Questions.class);
        String corpusSha = RagEvaluation.sha(corpusPath);
        String querySha = RagEvaluation.sha(queryPath);
        assertEquals(corpusSha, questions.corpusSha256(), "题库与标注版本不匹配");
        var documents =
                corpus.documents().stream()
                        .sorted(Comparator.comparingLong(RagEvaluation.Document::id))
                        .toList();
        List<Chunk> chunks = chunks(documents);
        validate(questions, documents, chunks);
        var queries = questions.queries().stream().filter(q -> split.equals(q.split())).toList();
        assertFalse(queries.isEmpty(), "当前划分没有评测题");
        var byId = new HashMap<Long, RagEvaluation.Document>();
        documents.forEach(doc -> byId.put(doc.id(), doc));

        String embeddingModel = requiredProperty("embeddingModel");
        String embeddingArtifact = requiredProperty("embeddingArtifact");
        String chatModel = requiredProperty("chatModel");
        String chatArtifact = requiredProperty("chatArtifact");
        String chatUrl = requiredProperty("chatUrl");
        String runtime = requiredProperty("runtime");
        boolean generate = Boolean.parseBoolean(property("generate", "true"));
        boolean gate = Boolean.getBoolean("rag.real.evidenceGate");
        boolean rerank = Boolean.getBoolean("rag.real.rerank");
        double minimumScore = Double.parseDouble(property("rerankMinimumScore", "-1"));
        assertTrue(Double.isFinite(minimumScore));
        boolean grounded = Boolean.getBoolean("rag.real.groundedAnswer");
        Files.createDirectories(output);

        Path inputPath = Path.of(requiredProperty("vectors"));
        var expectedInput =
                new Input(
                        corpusSha,
                        querySha,
                        embeddingModel,
                        embeddingArtifact,
                        split,
                        CHUNK_SIZE,
                        OVERLAP,
                        0,
                        null,
                        0,
                        0,
                        List.of(),
                        Map.of());
        var vectors = loadOrCreateVectors(inputPath, expectedInput, chunks, queries);
        var vectorSha = RagEvaluation.sha(inputPath);
        var chat = model(chatUrl, chatModel, embeddingModel);
        var rankClient =
                rerank ? model(requiredProperty("rerankUrl"), chatModel, embeddingModel) : null;
        List<Result> results = new ArrayList<>();
        for (int i = 0; i < queries.size(); i++) {
            var query = queries.get(i);
            List<RagRetriever.Document> scope = new ArrayList<>();
            for (int pos = 0; pos < chunks.size(); pos++) {
                Chunk chunk = chunks.get(pos);
                if (inScope(byId.get(chunk.questionId()), query))
                    scope.add(
                            new RagRetriever.Document(
                                    pos + 1L,
                                    chunk.questionId(),
                                    chunk.number(),
                                    chunk.text(),
                                    "",
                                    vectors.chunks().get(pos)));
            }
            double[] queryVector = vectors.queries().get(query.id());
            Map<RagRetriever.Channels, Scores> retrieval =
                    new EnumMap<>(RagRetriever.Channels.class);
            RagRetriever.Explanation hybrid = null;
            for (var channel : RagRetriever.Channels.values()) {
                var explanation =
                        retriever.explain(
                                query.question(),
                                scope,
                                queryVector,
                                TOP_K,
                                MIN_SIMILARITY,
                                query.focusQuestionId(),
                                channel,
                                gate && channel == RagRetriever.Channels.HYBRID);
                retrieval.put(channel, score(query, explanation.results()));
                if (channel == RagRetriever.Channels.HYBRID) hybrid = explanation;
            }
            assertNotNull(hybrid);
            var appHits =
                    retriever.retrieve(
                            query.question(),
                            scope,
                            queryVector,
                            TOP_K,
                            MIN_SIMILARITY,
                            query.focusQuestionId(),
                            gate);
            assertEquals(
                    appHits,
                    hybrid.results().stream().map(RagRetriever.Evidence::hit).toList(),
                    "评测混合排序必须与应用入口一致");
            var selected = hybrid.results();
            Rerank rank = null;
            if (rerank && !selected.isEmpty()) {
                long start = System.nanoTime();
                var scores = rankClient.rerank(query.question(), selected);
                rank =
                        new Rerank(
                                retrieval.get(RagRetriever.Channels.HYBRID).candidates(),
                                scores.values(),
                                scores.input(),
                                elapsed(start));
                selected = RagReranker.select(selected, scores, minimumScore);
                retrieval.put(RagRetriever.Channels.HYBRID, score(query, selected));
            }
            var generation = generate ? generate(chat, query, selected, byId) : null;
            results.add(
                    new Result(
                            query,
                            retrieval,
                            split.equals("development") && !Boolean.getBoolean("rag.real.compact")
                                    ? retriever.diagnostics(query.question(), scope, queryVector)
                                    : List.of(),
                            rank,
                            generation));
            System.out.printf(
                    Locale.ROOT,
                    "%s %d/%d %s %s%n",
                    split,
                    i + 1,
                    queries.size(),
                    query.id(),
                    generation == null ? "" : generation.status());
        }
        var report =
                new Report(
                        requiredProperty("label"),
                        Instant.now().toString(),
                        split,
                        corpusSha,
                        querySha,
                        vectorSha,
                        embeddingModel,
                        embeddingArtifact,
                        chatModel,
                        chatArtifact,
                        runtime,
                        TOP_K,
                        CHUNK_SIZE,
                        OVERLAP,
                        MIN_SIMILARITY,
                        vectors.dimensions(),
                        generate,
                        gate,
                        rerank ? requiredProperty("rerankModel") : null,
                        rerank ? requiredProperty("rerankArtifact") : null,
                        rerank ? minimumScore : null,
                        grounded,
                        Integer.getInteger("rag.real.maxAnswerTokens", 4096),
                        vectors.embeddingMillis(),
                        vectors.embeddingInputTokens(),
                        vectors.embeddingCalls(),
                        List.copyOf(results));
        Files.writeString(
                output.resolve(split + ".json"),
                json.writerWithDefaultPrettyPrinter().writeValueAsString(report) + "\n",
                UTF_8);
    }

    RagModelClient model(String url, String chatModel, String embeddingModel) {
        String host = java.net.URI.create(url).getHost();
        boolean loopback = Set.of("127.0.0.1", "localhost", "[::1]").contains(host);
        String key = loopback ? "local-eval" : System.getenv("RAG_EVAL_API_KEY");
        if (key == null || key.isBlank()) {
            fail("远程评测端点需显式设置 RAG_EVAL_API_KEY");
        }
        var ai =
                new AiProperties(
                        "compatible",
                        url,
                        key,
                        chatModel,
                        TIMEOUT_SECONDS,
                        1,
                        1,
                        0,
                        1000,
                        false,
                        300,
                        "json_object",
                        null,
                        null);
        var rag =
                new RagProperties(
                        chatModel,
                        true,
                        embeddingModel,
                        1,
                        5000,
                        10000,
                        CHUNK_SIZE,
                        OVERLAP,
                        TOP_K,
                        EMBEDDING_BATCH,
                        3,
                        MIN_SIMILARITY,
                        null,
                        null,
                        null,
                        false,
                        Boolean.getBoolean("rag.real.rerank"),
                        property("rerankModel", ""),
                        Double.parseDouble(property("rerankMinimumScore", "-1")),
                        null,
                        "",
                        "",
                        Boolean.getBoolean("rag.real.groundedAnswer"),
                        Integer.getInteger("rag.real.maxAnswerTokens", 4096),
                        false,
                        false);
        var client = new RagModelClient(ai, rag, json, new AiVisionClient(ai, json));
        assertTrue(client.generationEnabled(), "兼容模型配置无效");
        return client;
    }

    Input loadOrCreateVectors(Path path, Input expected, List<Chunk> chunks, List<Query> queries)
            throws Exception {
        Input result;
        if (Files.isRegularFile(path)) {
            result = json.readValue(Files.readString(path, UTF_8), Input.class);
        } else {
            assertFalse(Boolean.getBoolean("rag.real.reuse"), "需要先生成同一份向量缓存");
            var embed =
                    model(
                            requiredProperty("embeddingUrl"),
                            expected.embeddingModel(),
                            expected.embeddingModel());
            List<String> texts = new ArrayList<>(chunks.stream().map(Chunk::text).toList());
            texts.addAll(queries.stream().map(Query::question).toList());
            List<double[]> vectors = new ArrayList<>();
            long tokens = 0;
            boolean usageKnown = true;
            int calls = 0;
            long embeddingStart = System.nanoTime();
            for (int from = 0; from < texts.size(); from += EMBEDDING_BATCH) {
                var resultBatch =
                        embed.embed(
                                texts.subList(
                                        from, Math.min(texts.size(), from + EMBEDDING_BATCH)));
                vectors.addAll(resultBatch.values());
                calls++;
                if (resultBatch.input() == null) usageKnown = false;
                else tokens += resultBatch.input();
            }
            Map<String, double[]> queryVectors = new LinkedHashMap<>();
            for (int i = 0; i < queries.size(); i++)
                queryVectors.put(queries.get(i).id(), vectors.get(i + chunks.size()));
            result =
                    new Input(
                            expected.corpusSha256(),
                            expected.queriesSha256(),
                            expected.embeddingModel(),
                            expected.embeddingArtifact(),
                            expected.split(),
                            CHUNK_SIZE,
                            OVERLAP,
                            vectors.getFirst().length,
                            usageKnown ? tokens : null,
                            calls,
                            elapsed(embeddingStart),
                            List.copyOf(vectors.subList(0, chunks.size())),
                            queryVectors);
            validateVectors(result, expected, chunks, queries);
            Files.createDirectories(path.toAbsolutePath().getParent());
            Files.writeString(path, json.writeValueAsString(result), UTF_8);
        }
        validateVectors(result, expected, chunks, queries);
        return result;
    }

    private static void validateVectors(
            Input v, Input expected, List<Chunk> chunks, List<Query> queries) {
        assertEquals(expected.corpusSha256(), v.corpusSha256(), "向量缓存题库不匹配");
        assertEquals(expected.queriesSha256(), v.queriesSha256(), "向量缓存问题不匹配");
        assertEquals(expected.embeddingModel(), v.embeddingModel(), "向量缓存模型不匹配");
        assertEquals(expected.embeddingArtifact(), v.embeddingArtifact(), "向量缓存模型指纹不匹配");
        assertEquals(expected.split(), v.split(), "向量缓存评测划分不匹配");
        assertEquals(CHUNK_SIZE, v.chunkSize());
        assertEquals(OVERLAP, v.overlap());
        assertTrue(v.dimensions() >= 1 && v.dimensions() <= 4096);
        assertEquals(chunks.size(), v.chunks().size());
        assertEquals(
                new LinkedHashSet<>(queries.stream().map(Query::id).toList()),
                v.queries().keySet());
        for (var vector : v.chunks()) validateVector(vector, v.dimensions());
        for (var vector : v.queries().values()) validateVector(vector, v.dimensions());
    }

    private static void validateVector(double[] vector, int size) {
        assertEquals(size, vector.length, "向量维度不匹配");
        boolean nonzero = false;
        for (double value : vector) {
            assertTrue(Double.isFinite(value) && Math.abs(value) <= 1e6, "向量缓存有非有限值");
            nonzero |= value != 0;
        }
        assertTrue(nonzero, "向量范数为零");
    }

    Scores score(Query query, List<RagRetriever.Evidence> hits) {
        Set<Long> relevant = new HashSet<>(query.checks().stream().map(Check::questionId).toList());
        List<Candidate> candidates = new ArrayList<>();
        Set<Long> recovered = new HashSet<>();
        for (var evidence : hits) {
            var hit = evidence.hit();
            var document = hit.document();
            if (relevant.contains(document.questionId())) recovered.add(document.questionId());
            candidates.add(
                    new Candidate(
                            candidates.size() + 1,
                            document.questionId(),
                            document.chunkNumber(),
                            hit.method(),
                            evidence.keywordCoverage(),
                            evidence.cosineSimilarity(),
                            hit.score()));
        }
        int evidenceChecks = 0;
        for (var check : query.checks()) {
            if (hits.stream()
                    .anyMatch(
                            e ->
                                    e.hit().document().questionId() == check.questionId()
                                            && e.hit()
                                                    .document()
                                                    .content()
                                                    .contains(check.anchor()))) evidenceChecks++;
        }
        return new Scores(List.copyOf(candidates), recovered.size(), evidenceChecks);
    }

    private Generation generate(
            RagModelClient chat,
            Query query,
            List<RagRetriever.Evidence> hits,
            Map<Long, RagEvaluation.Document> byId) {
        if (hits.isEmpty()) return new Generation("NO_HITS", null, List.of(), null, null, null, 0);
        List<RagDtos.Source> sources = new ArrayList<>();
        for (var evidence : hits) {
            var hit = evidence.hit();
            var document = hit.document();
            sources.add(
                    new RagDtos.Source(
                            "S" + (sources.size() + 1),
                            document.questionId(),
                            document.chunkNumber(),
                            "",
                            byId.get(document.questionId()).subject(),
                            List.of(),
                            document.content(),
                            hit.score(),
                            hit.method(),
                            document.documentHash(),
                            null,
                            true,
                            false));
        }
        long start = System.nanoTime();
        try {
            var result = chat.answer(query.question(), sources);
            return new Generation(
                    result.insufficient() ? "REFUSED" : "ANSWERED",
                    result.text(),
                    result.citations(),
                    null,
                    result.input(),
                    result.output(),
                    elapsed(start));
        } catch (AiException e) {
            return new Generation(
                    "ERROR",
                    e.getMessage(),
                    List.of(),
                    e.getCode(),
                    e.getInputTokens(),
                    e.getOutputTokens(),
                    elapsed(start));
        }
    }

    static List<Chunk> chunks(List<RagEvaluation.Document> documents) {
        List<Chunk> chunks = new ArrayList<>();
        for (var doc : documents) {
            List<String> parts = RagChunker.split(doc.text(), CHUNK_SIZE, OVERLAP);
            for (int i = 0; i < parts.size(); i++) chunks.add(new Chunk(doc.id(), i, parts.get(i)));
        }
        return List.copyOf(chunks);
    }

    static void validate(
            Questions questions, List<RagEvaluation.Document> documents, List<Chunk> chunks) {
        assertEquals(1, questions.version());
        assertFalse(questions.labelProvenance().isBlank());
        assertTrue(questions.queries().size() >= 2 && questions.queries().size() <= 200);
        Set<String> ids = new HashSet<>(), splits = new HashSet<>();
        for (var q : questions.queries()) {
            assertTrue(ids.add(q.id()) && !q.id().isBlank(), "题号重复或为空");
            assertTrue(Set.of("development", "holdout").contains(q.split()), "未知的数据划分");
            splits.add(q.split());
            assertTrue(!q.question().isBlank() && q.question().length() <= 2000);
            assertTrue(
                    q.reviewStatus() == null
                            || Set.of("ACTIVE", "MASTERED").contains(q.reviewStatus()));
            var scope =
                    documents.stream()
                            .filter(d -> inScope(d, q))
                            .map(RagEvaluation.Document::id)
                            .toList();
            if (q.focusQuestionId() != null)
                assertTrue(scope.contains(q.focusQuestionId()), q.id());
            Set<String> unique = new HashSet<>();
            for (var check : q.checks()) {
                assertTrue(scope.contains(check.questionId()), "证据题超出范围：" + q.id());
                assertFalse(check.anchor().isBlank());
                assertFalse(check.expected().isBlank());
                assertTrue(unique.add(check.questionId() + ":" + check.anchor()), q.id());
                assertTrue(
                        chunks.stream()
                                .anyMatch(
                                        c ->
                                                c.questionId() == check.questionId()
                                                        && c.text().contains(check.anchor())),
                        "缺少证据片段：" + q.id());
            }
        }
        assertEquals(Set.of("development", "holdout"), splits);
    }

    static boolean inScope(RagEvaluation.Document doc, Query q) {
        return (q.subject() == null || q.subject().equals(doc.subject()))
                && (q.reviewStatus() == null || q.reviewStatus().equals(doc.reviewStatus()));
    }

    private static String property(String name, String defaultValue) {
        return System.getProperty("rag.real." + name, defaultValue);
    }

    private static String requiredProperty(String name) {
        String value = property(name, "");
        assertFalse(value.isBlank(), "缺少 -Drag.real." + name);
        return value;
    }

    private static long elapsed(long start) {
        return (System.nanoTime() - start) / 1_000_000L;
    }
}
