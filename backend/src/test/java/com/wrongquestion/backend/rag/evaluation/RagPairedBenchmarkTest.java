package com.wrongquestion.backend.rag.evaluation;

import static org.junit.jupiter.api.Assertions.*;

import com.wrongquestion.backend.ai.AiException;
import com.wrongquestion.backend.rag.*;
import com.wrongquestion.backend.rag.evaluation.RagRealModelBenchmarkTest.*;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

import tools.jackson.databind.ObjectMapper;

import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.MessageDigest;
import java.util.*;

/** Opt-in local evaluation. No database, external keys or user data. */
@EnabledIfSystemProperty(named = "rag.paired", matches = "true")
class RagPairedBenchmarkTest {
    private final ObjectMapper json = new ObjectMapper();
    private final RagRealModelBenchmarkTest benchmark = new RagRealModelBenchmarkTest();
    private final RagRetriever retriever = new RagRetriever();
    private final Path out = Path.of(System.getProperty("rag.paired.out", "target/paired"));
    private static final String EMB = "qwen3-embedding-0.6b",
            CHAT = "qwen2.5-3b-instruct",
            RANK = "bge-reranker-v2-m3";
    private static final String EMB_HASH =
            "sha256:06507c7b42688469c4e7298b0a1e16deff06caf291cf0a5b278c308249c3e439";
    private static final String RANK_HASH =
            "sha256:a43c7c9b11a4c1517e5bf95151960e1621d1b72f7a493364b01e386cf1aaa1d3";
    private static final String CHAT_HASH =
            "sha256:626b4a6678b86442240e33df819e00132d3ba7dddfe1cdc4fbb18e0a9615c62d";
    private static final String LOCAL = "http://127.0.0.1:";
    private static final String EMB_URL = LOCAL + "18141/v1",
            RANK_URL = LOCAL + "18142/v1",
            CHAT_URL = LOCAL + "18143/v1";
    private static final int TOP = 6;
    private static final double THRESHOLD = -1;
    private static final Map<String, String> SETS =
            Map.of("dev", "verified/", "test", "verified/", "v1", "", "v2", "expanded/");

    private record Sample(
            String suite,
            Path corpus,
            Path labels,
            String split,
            List<RagEvaluation.Document> docs,
            List<Chunk> chunks,
            List<Query> queries,
            List<Query> inputs) {}

    private Sample sample(String suite) throws Exception {
        var dir = Path.of("../evaluation/rag").resolve(Objects.requireNonNull(SETS.get(suite)));
        var corpus = dir.resolve("dataset.json");
        var labels = dir.resolve(suite.equals("v1") ? "real/queries-v1.json" : "queries.json");
        var docs =
                RagEvaluation.read(corpus).documents().stream()
                        .sorted(Comparator.comparingLong(RagEvaluation.Document::id))
                        .toList();
        var all = json.readValue(Files.readString(labels), Questions.class);
        assertEquals(RagEvaluation.sha(corpus), all.corpusSha256());
        var chunks = RagRealModelBenchmarkTest.chunks(docs);
        RagRealModelBenchmarkTest.validate(all, docs, chunks);
        String split = suite.equals("dev") ? "development" : "holdout";
        var queries = all.queries().stream().filter(q -> q.split().equals(split)).toList();
        var inputs = new ArrayList<>(queries);
        for (Query q : queries) {
            var parts = parts(q);
            if (parts.size() > 1)
                for (int i = 0; i < parts.size(); i++) {
                    inputs.add(
                            new Query(
                                    q.id() + "/" + i,
                                    split,
                                    "part",
                                    parts.get(i),
                                    q.subject(),
                                    q.reviewStatus(),
                                    null,
                                    List.of()));
                }
        }
        return new Sample(suite, corpus, labels, split, docs, chunks, queries, inputs);
    }

    static List<String> parts(Query q) {
        return RagQueryPlan.split(q.question(), true, q.focusQuestionId(), false);
    }

    private String sha(String text) throws Exception {
        return HexFormat.of()
                .formatHex(
                        MessageDigest.getInstance("SHA-256")
                                .digest(text.getBytes(StandardCharsets.UTF_8)));
    }

    private Path vectors(Sample s) {
        return out.resolve(s.suite() + "-vectors.json");
    }

    private Input embeddings(Sample s) throws Exception {
        String plan =
                sha(
                        RagEvaluation.sha(s.labels())
                                + json.writeValueAsString(
                                        s.inputs().stream().map(Query::question).toList()));
        var params =
                new Input(
                        RagEvaluation.sha(s.corpus()),
                        plan,
                        EMB,
                        EMB_HASH,
                        s.split(),
                        900,
                        100,
                        0,
                        null,
                        0,
                        0,
                        List.of(),
                        Map.of());
        return benchmark.loadOrCreateVectors(vectors(s), params, s.chunks(), s.inputs());
    }

    @Test
    void run() throws Exception {
        String phase = System.getProperty("rag.paired.phase");
        System.setProperty("rag.real.embeddingUrl", EMB_URL);
        System.setProperty("rag.real.rerankModel", RANK);
        System.setProperty("rag.real.rerank", "true");
        System.setProperty("rag.real.groundedAnswer", "true");
        System.setProperty("rag.real.maxAnswerTokens", "256");
        Files.createDirectories(out);
        for (String suite : System.getProperty("rag.paired.sets", "dev").split(",")) {
            var s = sample(suite);
            if (!phase.equals("vectors")) assertTrue(Files.exists(vectors(s)), "需要先生成向量");
            Input data = embeddings(s);
            System.out.println(
                    suite
                            + " "
                            + phase
                            + " vectors="
                            + data.queries().size()
                            + " docs="
                            + data.chunks().size());
            if (phase.equals("vectors")) continue;
            process(s, data, phase);
        }
    }

    record Segment(
            String question,
            List<Candidate> pool,
            List<Double> scores,
            List<Candidate> kept,
            Long tokens,
            long millis) {}

    record Plan(List<Segment> parts, Scores hits, List<List<Integer>> refs) {}

    record Row(String id, Plan before, Plan split) {}

    record Rankings(
            String suite,
            String corpus,
            String labels,
            String cache,
            String embedding,
            String ranker,
            int topK,
            double threshold,
            List<Row> rows) {}

    private List<RagRetriever.Document> scope(Sample s, Query q, Input data) {
        Set<Long> allowed = new HashSet<>();
        for (var doc : s.docs())
            if (RagRealModelBenchmarkTest.inScope(doc, q)) allowed.add(doc.id());
        List<RagRetriever.Document> docs = new ArrayList<>();
        for (int i = 0; i < s.chunks().size(); i++) {
            var chunk = s.chunks().get(i);
            if (allowed.contains(chunk.questionId()))
                docs.add(
                        new RagRetriever.Document(
                                i + 1L,
                                chunk.questionId(),
                                chunk.number(),
                                chunk.text(),
                                "",
                                data.chunks().get(i)));
        }
        return docs;
    }

    private Plan rank(
            Query q,
            List<String> parts,
            List<RagRetriever.Document> docs,
            Input data,
            RagModelClient ranker) {
        var groups = new ArrayList<List<RagRetriever.Evidence>>();
        var trace = new ArrayList<Segment>();
        for (int i = 0; i < parts.size(); i++) {
            String part = parts.get(i);
            double[] v = data.queries().get(parts.size() == 1 ? q.id() : q.id() + "/" + i);
            assertNotNull(v);
            var pool =
                    retriever
                            .explain(
                                    part,
                                    docs,
                                    v,
                                    TOP,
                                    .45,
                                    q.focusQuestionId(),
                                    RagRetriever.Channels.HYBRID,
                                    true)
                            .results();
            var kept = pool;
            List<Double> scores = List.of();
            long ms = 0;
            Long tokens = 0L;
            if (!pool.isEmpty()) {
                long start = System.nanoTime();
                var rank = ranker.rerank(part, pool);
                ms = (System.nanoTime() - start) / 1000000;
                scores = rank.values();
                tokens = rank.input();
                kept = RagReranker.select(pool, rank, THRESHOLD);
            }
            groups.add(kept);
            trace.add(
                    new Segment(
                            part,
                            benchmark.score(q, pool).candidates(),
                            scores,
                            benchmark.score(q, kept).candidates(),
                            tokens,
                            ms));
        }
        var selected = RagQueryPlan.merge(groups, TOP);
        return new Plan(trace, benchmark.score(q, selected.sources()), selected.indices());
    }

    private void save(Path target, Object report) throws Exception {
        Files.createDirectories(target.getParent());
        Files.writeString(
                target,
                json.writerWithDefaultPrettyPrinter().writeValueAsString(report) + "\n",
                StandardOpenOption.CREATE_NEW);
    }

    private void process(Sample s, Input data, String phase) throws Exception {
        var path = out.resolve("ranking").resolve(s.suite() + ".json");
        if (phase.equals("rank")) {
            assertFalse(Files.exists(path), "输出已存在");
            var model = benchmark.model(RANK_URL, CHAT, EMB);
            List<Row> rows = new ArrayList<>();
            for (var q : s.queries()) {
                var docs = scope(s, q, data);
                var base = rank(q, List.of(q.question()), docs, data, model);
                var parts = parts(q);
                Plan split = parts.size() == 1 ? null : rank(q, parts, docs, data, model);
                rows.add(new Row(q.id(), base, split));
                System.out.println(
                        "rank " + s.suite() + " " + rows.size() + "/" + s.queries().size());
            }
            save(
                    path,
                    new Rankings(
                            s.suite(),
                            RagEvaluation.sha(s.corpus()),
                            RagEvaluation.sha(s.labels()),
                            RagEvaluation.sha(vectors(s)),
                            EMB_HASH,
                            RANK_HASH,
                            TOP,
                            THRESHOLD,
                            rows));
            return;
        }
        assertEquals("answer", phase);
        var ranks = json.readValue(Files.readString(path), Rankings.class);
        assertEquals(s.suite(), ranks.suite());
        assertEquals(RagEvaluation.sha(s.corpus()), ranks.corpus());
        assertEquals(RagEvaluation.sha(s.labels()), ranks.labels());
        assertEquals(RagEvaluation.sha(vectors(s)), ranks.cache());
        assertEquals(
                s.queries().stream().map(Query::id).toList(),
                ranks.rows().stream().map(Row::id).toList());
        generateAll(s, ranks);
    }

    private record Audit(String result, String source, Long input, Long output, long millis) {}

    private record Draft(Generation generation, Audit audit) {}

    private record Comparison(String id, Draft before, Draft split) {}

    private record Answers(
            String suite, String rankSha, String chat, int maxTokens, List<Comparison> rows) {}

    private void generateAll(Sample s, Rankings ranks) throws Exception {
        var dest = out.resolve("answers").resolve(s.suite() + ".json");
        assertFalse(Files.exists(dest), "输出已存在");
        var model = benchmark.model(CHAT_URL, CHAT, EMB);
        List<Comparison> results = new ArrayList<>();
        for (int i = 0; i < s.queries().size(); i++) {
            var q = s.queries().get(i);
            var row = ranks.rows().get(i);
            assertEquals(parts(q).size() > 1, row.split() != null);
            var a = generate(s, q, row.before(), model);
            Draft b = row.split() != null ? generate(s, q, row.split(), model) : null;
            results.add(new Comparison(q.id(), a, b));
            System.out.println(
                    "answer " + s.suite() + " " + results.size() + "/" + s.queries().size());
        }
        save(
                dest,
                new Answers(
                        s.suite(),
                        RagEvaluation.sha(out.resolve("ranking").resolve(s.suite() + ".json")),
                        CHAT_HASH,
                        256,
                        results));
    }

    private Draft generate(Sample s, Query q, Plan plan, RagModelClient model) {
        var src = new ArrayList<RagDtos.Source>();
        for (var c : plan.hits().candidates()) {
            var doc =
                    s.docs().stream()
                            .filter(d -> d.id() == c.questionId())
                            .findFirst()
                            .orElseThrow();
            var text =
                    s.chunks().stream()
                            .filter(
                                    d ->
                                            d.questionId() == c.questionId()
                                                    && d.number() == c.chunkNumber())
                            .findFirst()
                            .orElseThrow()
                            .text();
            src.add(
                    new RagDtos.Source(
                            "S" + c.referenceNumber(),
                            c.questionId(),
                            c.chunkNumber(),
                            "",
                            doc.subject(),
                            List.of(),
                            text,
                            c.rankScore(),
                            c.method(),
                            "",
                            null,
                            true,
                            false));
        }
        if (src.isEmpty() || plan.refs().stream().anyMatch(List::isEmpty)) {
            String status = src.isEmpty() ? "NO_HITS" : "PARTIAL";
            return new Draft(new Generation(status, null, List.of(), null, null, null, 0), null);
        }
        var parts = plan.parts().stream().map(Segment::question).toList();
        long t = System.nanoTime();
        RagModelClient.Answer a;
        try {
            a = model.answer(q.question(), src, parts, plan.refs());
        } catch (AiException e) {
            if (!"RAG_INVALID_OUTPUT".equals(e.getCode())) throw e;
            return new Draft(
                    new Generation(
                            "ERROR",
                            e.getMessage(),
                            List.of(),
                            e.getCode(),
                            e.getInputTokens(),
                            e.getOutputTokens(),
                            (System.nanoTime() - t) / 1000000),
                    null);
        }
        Generation gen =
                new Generation(
                        a.insufficient() ? "REFUSED" : "ANSWERED",
                        a.text(),
                        a.citations(),
                        null,
                        a.input(),
                        a.output(),
                        (System.nanoTime() - t) / 1000000);
        if (a.insufficient()) return new Draft(gen, null);
        var review = RagFactCheck.review(parts, a, src);
        var veto = RagFactCheck.veto(review, plan.refs(), src);
        if (veto.isPresent())
            return new Draft(gen, new Audit(veto.get().name(), "LOCAL", 0L, 0L, 0));
        t = System.nanoTime();
        try {
            var vote = model.verify(review);
            return new Draft(
                    gen,
                    new Audit(
                            vote.decision().name(),
                            "MODEL",
                            vote.input(),
                            vote.output(),
                            (System.nanoTime() - t) / 1000000));
        } catch (AiException e) {
            if (!"RAG_INVALID_OUTPUT".equals(e.getCode())) throw e;
            return new Draft(
                    gen,
                    new Audit(
                            "ERROR",
                            "MODEL",
                            e.getInputTokens(),
                            e.getOutputTokens(),
                            (System.nanoTime() - t) / 1000000));
        }
    }
}
