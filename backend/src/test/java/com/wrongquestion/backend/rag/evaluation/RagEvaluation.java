package com.wrongquestion.backend.rag.evaluation;

import com.wrongquestion.backend.rag.RagChunker;
import com.wrongquestion.backend.rag.RagRetriever;

import tools.jackson.databind.ObjectMapper;

import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.MessageDigest;
import java.util.*;

/** Offline only; deliberately has no Spring context, database, HTTP client or model keys. */
public final class RagEvaluation {
    public record Document(long id, String subject, String reviewStatus, String text) {}

    public record Query(
            String id,
            String split,
            String category,
            String question,
            String subject,
            String reviewStatus,
            Long focusQuestionId,
            List<Long> relevantQuestionIds) {}

    public record Dataset(
            int version,
            String name,
            String provenance,
            List<Document> documents,
            List<Query> queries) {}

    public record Settings(int topK, int chunkSize, int chunkOverlap) {
        public Settings {
            require(topK >= 1 && topK <= 8, "topK 应为 1～8");
            require(chunkSize >= 300 && chunkSize <= 1200, "chunkSize 应为 300～1200");
            require(chunkOverlap >= 0 && chunkOverlap <= 200, "chunkOverlap 应为 0～200");
        }
    }

    public record Ranked(
            long questionId,
            int chunkNumber,
            double keywordScore,
            double rankingScore,
            List<String> matchedTerms) {}

    public record CaseResult(
            String id,
            String split,
            String category,
            String question,
            List<Long> relevantQuestionIds,
            List<Long> retrievedQuestionIds,
            boolean answerable,
            boolean hit,
            double precision,
            double recall,
            double reciprocalRank,
            boolean falsePositive,
            List<Ranked> chunks) {}

    public record Metrics(
            int cases,
            int answerableCases,
            int noEvidenceCases,
            Double hitAtK,
            Double precisionAtK,
            Double recallAtK,
            Double mrrAtK,
            Double noEvidenceFalsePositiveRate) {}

    public record Report(
            String datasetName,
            String provenance,
            String datasetSha256,
            String mode,
            Settings settings,
            Map<String, Metrics> bySplit,
            Map<String, Metrics> byCategory,
            List<CaseResult> cases,
            List<String> limitations) {}

    private final RagRetriever retriever = new RagRetriever();

    public static Dataset read(Path path) throws Exception {
        require(
                Files.isRegularFile(path) && Files.size(path) <= 10 * 1024 * 1024,
                "数据集不存在或超过 10 MiB");
        var data = new ObjectMapper().readValue(datasetText(path), Dataset.class);
        validate(data);
        return data;
    }

    public static void validate(Dataset data) {
        require(data != null && data.version() == 1, "只支持 version=1 的数据集");
        require(text(data.name()) && text(data.provenance()), "必须说明数据集名称和来源");
        require(
                data.documents() != null
                        && !data.documents().isEmpty()
                        && data.documents().size() <= 5000,
                "资料应为 1～5000 道题");
        require(
                data.queries() != null
                        && !data.queries().isEmpty()
                        && data.queries().size() <= 1000,
                "查询应为 1～1000 条");
        Map<Long, Document> ids = new HashMap<>();
        for (var doc : data.documents()) {
            require(
                    doc != null
                            && doc.id() > 0
                            && text(doc.subject())
                            && text(doc.text())
                            && doc.text().length() <= 100000,
                    "资料编号、科目或文本不合法");
            require(
                    Set.of("ACTIVE", "MASTERED").contains(Objects.toString(doc.reviewStatus(), "")),
                    "资料掌握状态不合法");
            require(ids.put(doc.id(), doc) == null, "资料编号重复");
        }
        Set<String> queryIds = new HashSet<>(), splits = new HashSet<>();
        for (var q : data.queries()) {
            require(q != null && text(q.id()) && queryIds.add(q.id()), "查询编号为空或重复");
            require(
                    Set.of("development", "holdout").contains(Objects.toString(q.split(), "")),
                    "查询集必须为 development 或 holdout");
            splits.add(q.split());
            require(
                    text(q.question()) && q.question().length() <= 2000 && text(q.category()),
                    "问题或分类不合法");
            require(
                    q.reviewStatus() == null
                            || Set.of("ACTIVE", "MASTERED").contains(q.reviewStatus()),
                    "查询掌握范围不合法");
            require(q.subject() == null || text(q.subject()), "科目范围不得为空白");
            require(q.relevantQuestionIds() != null, "必须显式标注来源；无资料使用空数组");
            require(
                    new HashSet<>(q.relevantQuestionIds()).size() == q.relevantQuestionIds().size(),
                    "标准来源重复");
            for (var id : q.relevantQuestionIds())
                require(
                        ids.containsKey(id) && inScope(ids.get(id), q),
                        "标准来源不存在或不在查询范围内：" + q.id());
            require(
                    q.focusQuestionId() == null
                            || (ids.containsKey(q.focusQuestionId())
                                    && inScope(ids.get(q.focusQuestionId()), q)),
                    "指定错题不在范围内");
        }
        require(splits.equals(Set.of("development", "holdout")), "必须同时包含开发集和留出集");
    }

    public Report evaluate(Dataset data, Settings settings, String sha) {
        validate(data);
        List<CaseResult> cases = new ArrayList<>();
        for (var query : data.queries()) {
            List<RagRetriever.Document> chunks = new ArrayList<>();
            for (var doc :
                    data.documents().stream()
                            .filter(d -> inScope(d, query))
                            .sorted(Comparator.comparingLong(Document::id))
                            .toList()) {
                int number = 0;
                for (var chunk :
                        RagChunker.split(doc.text(), settings.chunkSize(), settings.chunkOverlap()))
                    chunks.add(
                            new RagRetriever.Document(
                                    chunks.size() + 1L, doc.id(), number++, chunk, "", null));
            }
            var result =
                    retriever.explain(
                            query.question(),
                            chunks,
                            null,
                            settings.topK(),
                            .45,
                            query.focusQuestionId());
            var ranked =
                    result.results().stream()
                            .map(
                                    e ->
                                            new Ranked(
                                                    e.hit().document().questionId(),
                                                    e.hit().document().chunkNumber(),
                                                    e.keywordScore(),
                                                    e.hit().score(),
                                                    e.matchedTerms()))
                            .toList();
            cases.add(score(query, ranked));
        }
        Map<String, Metrics> splits = new TreeMap<>(), categories = new TreeMap<>();
        cases.stream()
                .map(CaseResult::split)
                .distinct()
                .forEach(
                        s ->
                                splits.put(
                                        s,
                                        metrics(
                                                cases.stream()
                                                        .filter(c -> c.split().equals(s))
                                                        .toList())));
        cases.stream()
                .map(CaseResult::category)
                .distinct()
                .forEach(
                        s ->
                                categories.put(
                                        s,
                                        metrics(
                                                cases.stream()
                                                        .filter(c -> c.category().equals(s))
                                                        .toList())));
        return new Report(
                data.name(),
                data.provenance(),
                sha,
                "KEYWORD_ONLY",
                settings,
                splits,
                categories,
                List.copyOf(cases),
                List.of(
                        "只评估关键词检索，不调用模型或数据库；没有测量真实向量和回答质量。",
                        "先按线上策略选 K 个片段，再按首次出现去重为题目；同题片段不重复增加召回。",
                        "Hit / Precision / Recall / MRR 仅对有资料问题求宏平均；Precision 分母为实际返回的去重题数，无结果计"
                                + " 0；无资料问题单列误召回率。空分母输出 null。",
                        "自编教学语料不代表用户真实题库或线上分布；留出集用于回归，不应据此反复调参。",
                        "不测量容量、端到端响应时间、成本或答案事实正确率；排名分数不是概率。"));
    }

    public static CaseResult score(Query q, List<Ranked> ranked) {
        List<Long> retrieved = ranked.stream().map(Ranked::questionId).distinct().toList();
        Set<Long> relevant = new HashSet<>(q.relevantQuestionIds());
        long matches = retrieved.stream().filter(relevant::contains).count();
        double reciprocal = 0;
        for (int i = 0; i < retrieved.size(); i++)
            if (relevant.contains(retrieved.get(i))) {
                reciprocal = 1.0 / (i + 1);
                break;
            }
        return new CaseResult(
                q.id(),
                q.split(),
                q.category(),
                q.question(),
                q.relevantQuestionIds(),
                retrieved,
                !relevant.isEmpty(),
                matches > 0,
                retrieved.isEmpty() ? 0 : (double) matches / retrieved.size(),
                relevant.isEmpty() ? 0 : (double) matches / relevant.size(),
                reciprocal,
                relevant.isEmpty() && !retrieved.isEmpty(),
                List.copyOf(ranked));
    }

    public static Metrics metrics(List<CaseResult> cases) {
        var positive = cases.stream().filter(CaseResult::answerable).toList();
        var negative = cases.stream().filter(c -> !c.answerable()).toList();
        return new Metrics(
                cases.size(),
                positive.size(),
                negative.size(),
                positive.isEmpty()
                        ? null
                        : positive.stream().filter(CaseResult::hit).count()
                                / (double) positive.size(),
                positive.isEmpty()
                        ? null
                        : positive.stream()
                                .mapToDouble(CaseResult::precision)
                                .average()
                                .orElseThrow(),
                positive.isEmpty()
                        ? null
                        : positive.stream().mapToDouble(CaseResult::recall).average().orElseThrow(),
                positive.isEmpty()
                        ? null
                        : positive.stream()
                                .mapToDouble(CaseResult::reciprocalRank)
                                .average()
                                .orElseThrow(),
                negative.isEmpty()
                        ? null
                        : negative.stream().filter(CaseResult::falsePositive).count()
                                / (double) negative.size());
    }

    public static void write(Report report, Path directory) throws Exception {
        Files.createDirectories(directory);
        Files.writeString(
                directory.resolve("report.json"),
                new ObjectMapper().writerWithDefaultPrettyPrinter().writeValueAsString(report),
                StandardCharsets.UTF_8);
        Files.writeString(directory.resolve("report.md"), markdown(report), StandardCharsets.UTF_8);
    }

    public static String markdown(Report r) {
        StringBuilder out = new StringBuilder("# RAG 关键词检索评测报告\n\n");
        out.append("数据集：")
                .append(cell(r.datasetName()))
                .append("\n\n来源：")
                .append(cell(r.provenance()))
                .append("\n\n数据 SHA-256：")
                .append(r.datasetSha256())
                .append("\n\n")
                .append("模式：KEYWORD_ONLY；片段大小 ")
                .append(r.settings().chunkSize())
                .append("，重叠 ")
                .append(r.settings().chunkOverlap())
                .append("，K=")
                .append(r.settings().topK())
                .append("。\n\n");
        out.append(
                "| 分组 | 总例数 | 有资料 | 无资料 | Hit@K | Precision@K | Recall@K | MRR@K | 无资料误召回率 |\n"
                        + "| --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: |\n");
        r.bySplit().forEach((name, value) -> metricRow(out, name, value));
        out.append(
                "\n"
                    + "## 按查询分类\n\n"
                    + "| 分类 | 总例数 | 有资料 | 无资料 | Hit@K | Precision@K | Recall@K | MRR@K | 无资料误召回率"
                    + " |\n"
                    + "| --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: |\n");
        r.byCategory().forEach((name, value) -> metricRow(out, name, value));
        out.append("\n## 未完全召回与无资料误召回\n\n");
        var failures =
                r.cases().stream()
                        .filter(c -> c.falsePositive() || c.answerable() && c.recall() < 1)
                        .toList();
        if (failures.isEmpty()) out.append("本数据集在此配置下没有上述失败；不代表真实业务零错误。\n");
        for (var c : failures)
            out.append("- ")
                    .append(cell(c.id()))
                    .append(" / ")
                    .append(cell(c.split()))
                    .append("：")
                    .append(cell(c.question()))
                    .append("；标准来源 ")
                    .append(c.relevantQuestionIds())
                    .append("；返回 ")
                    .append(c.retrievedQuestionIds())
                    .append("。\n");
        out.append(
                "\n"
                        + "## 全部逐例结果\n\n"
                        + "| 编号 | 分组 | 问题 | 标准来源 | 返回题目 | Precision | Recall | RR | 无资料误召回 |\n"
                        + "| --- | --- | --- | --- | --- | ---: | ---: | ---: | --- |\n");
        for (var c : r.cases())
            out.append("| ")
                    .append(cell(c.id()))
                    .append(" | ")
                    .append(c.split())
                    .append(" | ")
                    .append(cell(c.question()))
                    .append(" | ")
                    .append(c.relevantQuestionIds())
                    .append(" | ")
                    .append(c.retrievedQuestionIds())
                    .append(" | ")
                    .append(c.answerable() ? format(c.precision()) : "—")
                    .append(" | ")
                    .append(c.answerable() ? format(c.recall()) : "—")
                    .append(" | ")
                    .append(c.answerable() ? format(c.reciprocalRank()) : "—")
                    .append(" | ")
                    .append(c.answerable() ? "—" : c.falsePositive() ? "是" : "否")
                    .append(" |\n");
        out.append("\n## 解释边界\n\n");
        r.limitations().forEach(l -> out.append("- ").append(l).append("\n"));
        return out.toString();
    }

    public static String compare(Report baseline, Report current) {
        require(
                Objects.equals(baseline.datasetSha256(), current.datasetSha256())
                        && baseline.mode().equals(current.mode()),
                "对比必须使用同一份数据集和检索模式");
        require(
                baseline.cases().stream()
                        .map(CaseResult::id)
                        .toList()
                        .equals(current.cases().stream().map(CaseResult::id).toList()),
                "对比查询不一致");
        StringBuilder out = new StringBuilder("# RAG 检索配置对比\n\n");
        out.append("数据 SHA-256：")
                .append(current.datasetSha256())
                .append("\n\n")
                .append("基线：")
                .append(baseline.settings())
                .append("；当前：")
                .append(current.settings())
                .append("。\n\n数值为当前减基线；无资料误召回率越低越好，其余指标越高越好。\n\n")
                .append(
                        "| 分组 | Δ Hit@K | Δ Precision@K | Δ Recall@K | Δ MRR@K | Δ 无资料误召回率 |\n"
                                + "| --- | ---: | ---: | ---: | ---: | ---: |\n");
        current.bySplit()
                .forEach(
                        (name, m) -> {
                            var b = baseline.bySplit().get(name);
                            require(b != null, "基线分组不一致");
                            out.append("| ")
                                    .append(name)
                                    .append(" | ")
                                    .append(delta(b.hitAtK(), m.hitAtK()))
                                    .append(" | ")
                                    .append(delta(b.precisionAtK(), m.precisionAtK()))
                                    .append(" | ")
                                    .append(delta(b.recallAtK(), m.recallAtK()))
                                    .append(" | ")
                                    .append(delta(b.mrrAtK(), m.mrrAtK()))
                                    .append(" | ")
                                    .append(
                                            delta(
                                                    b.noEvidenceFalsePositiveRate(),
                                                    m.noEvidenceFalsePositiveRate()))
                                    .append(" |\n");
                        });
        out.append("\n## 结果发生变化的查询\n\n");
        int changed = 0;
        for (int i = 0; i < current.cases().size(); i++) {
            var a = baseline.cases().get(i);
            var b = current.cases().get(i);
            if (!a.retrievedQuestionIds().equals(b.retrievedQuestionIds())) {
                changed++;
                out.append("- ")
                        .append(cell(b.id()))
                        .append("：")
                        .append(a.retrievedQuestionIds())
                        .append(" → ")
                        .append(b.retrievedQuestionIds())
                        .append("；Recall ")
                        .append(
                                b.answerable()
                                        ? format(a.recall()) + " → " + format(b.recall())
                                        : "不适用")
                        .append("。\n");
            }
        }
        if (changed == 0) out.append("返回题目序列没有变化。\n");
        return out.append("\n此对比只适用于标注语料与记录配置，不代表真实模型效果或统计显著性。\n").toString();
    }

    private static String delta(Double a, Double b) {
        return a == null || b == null ? "—" : format(b - a);
    }

    private static void metricRow(StringBuilder out, String name, Metrics m) {
        out.append("| ")
                .append(cell(name))
                .append(" | ")
                .append(m.cases())
                .append(" | ")
                .append(m.answerableCases())
                .append(" | ")
                .append(m.noEvidenceCases())
                .append(" | ")
                .append(format(m.hitAtK()))
                .append(" | ")
                .append(format(m.precisionAtK()))
                .append(" | ")
                .append(format(m.recallAtK()))
                .append(" | ")
                .append(format(m.mrrAtK()))
                .append(" | ")
                .append(format(m.noEvidenceFalsePositiveRate()))
                .append(" |\n");
    }

    private static String format(Double value) {
        return value == null ? "—" : String.format(Locale.ROOT, "%.4f", value);
    }

    private static String cell(String s) {
        return s.replace("|", "\\|").replace("\r", " ").replace("\n", " ");
    }

    private static boolean inScope(Document d, Query q) {
        return (q.subject() == null || q.subject().equals(d.subject()))
                && (q.reviewStatus() == null || q.reviewStatus().equals(d.reviewStatus()));
    }

    private static boolean text(String s) {
        return s != null && !s.isBlank();
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new IllegalArgumentException(message);
    }

    public static String sha(Path path) throws Exception {
        return HexFormat.of()
                .formatHex(
                        MessageDigest.getInstance("SHA-256")
                                .digest(
                                        datasetText(path)
                                                .replace("\r\n", "\n")
                                                .getBytes(StandardCharsets.UTF_8)));
    }

    private static String datasetText(Path path) throws Exception {
        String text = Files.readString(path, StandardCharsets.UTF_8);
        return text.startsWith("\uFEFF") ? text.substring(1) : text;
    }
}
