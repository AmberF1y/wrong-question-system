package com.wrongquestion.backend.rag;

import java.util.*;
import java.util.regex.Pattern;

/** Split independently worded questions, then enforce one global source budget. */
public final class RagQueryPlan {
    private RagQueryPlan() {}

    private static final Pattern ASK =
            Pattern.compile(
                    "什么|多少|哪|几|怎么|如何|为何|为什么|能否|可否|是否|有无|会不会|要不要|吗|呢|怎样|是几|谁|何时|会如何|请|求|计算|说明|解释|(?i:\\b(?:what|who|how|is|are|does|can|why|which)\\b)");
    private static final Pattern DEPENDENT =
            Pattern.compile(
                    "^(它|那[么个]|这种|这样|此时|上[一面述]|前者|后者|同样|如果是|再问|那又|那如果|接着|继续|为什么[？?]?$|为啥[？?]?$|why\\b)",
                    Pattern.CASE_INSENSITIVE);
    private static final int LIMIT = 3;

    public static List<String> split(
            String question, boolean enabled, Long focus, boolean followUp) {
        List<String> whole = List.of(question);
        if (!enabled || focus != null || followUp || question.contains("$$")) return whole;
        List<String> parts = new ArrayList<>();
        int start = 0;
        Deque<Character> closes = new ArrayDeque<>();
        String open = "(（[【{「“‘《", close = ")）]】}」”’》";
        for (int i = 0; i < question.length(); i++) {
            char c = question.charAt(i);
            if (c == '\\' && i + 1 < question.length()) {
                i++;
                continue;
            }
            if (!closes.isEmpty() && closes.peek() == c) {
                closes.pop();
                continue;
            }
            if (!closes.isEmpty() && "$`\"”’」".indexOf(closes.peek()) >= 0) continue;
            if (c == '$' || c == '`' || c == '"') {
                closes.push(c);
                continue;
            }
            int ix = open.indexOf(c);
            if (ix >= 0) {
                closes.push(close.charAt(ix));
                continue;
            }
            if (!closes.isEmpty()) continue;
            boolean mark = c == '？' || c == '?';
            if (c == '?'
                    && i > 0
                    && (question.charAt(i - 1) == '<' || question.charAt(i - 1) == '/')) continue;
            if (!mark && "；;\n，,".indexOf(c) < 0) continue;
            String left = question.substring(start, mark ? i + 1 : i).strip();
            String rest = question.substring(i + 1).strip();
            if (rest.isEmpty()) break;
            if (left.length() < 4 || (!mark && !ASK.matcher(left).find())) continue;
            if ((c == '，' || c == ',')
                    && (!ASK.matcher(rest.split("[?？；;\\n]", 2)[0]).find()
                            || rest.startsWith("还是")
                            || rest.startsWith("或者")
                            || rest.startsWith("以及")
                            || rest.startsWith("请")
                            || left.startsWith("如果")
                            || left.startsWith("若"))) continue;
            if (DEPENDENT.matcher(rest).find() || parts.size() == LIMIT - 1) return whole;
            parts.add(left);
            start = i + 1;
        }
        if (parts.isEmpty() || !closes.isEmpty()) return whole;
        String tail = question.substring(start).strip();
        if (tail.length() < 4
                || !(tail.endsWith("?") || tail.endsWith("？") || ASK.matcher(tail).find()))
            return whole;
        parts.add(tail);
        if (new HashSet<>(parts).size() != parts.size()) return whole;
        return List.copyOf(parts);
    }

    public record Selection(List<RagRetriever.Evidence> sources, List<List<Integer>> indices) {
        public boolean covered() {
            return indices.stream().noneMatch(List::isEmpty);
        }

        public List<Integer> missing() {
            List<Integer> out = new ArrayList<>();
            for (int i = 0; i < indices.size(); i++) if (indices.get(i).isEmpty()) out.add(i + 1);
            return List.copyOf(out);
        }
    }

    public static Selection merge(List<List<RagRetriever.Evidence>> groups, int budget) {
        if (groups.isEmpty() || groups.size() > LIMIT || budget < 1 || budget > 8)
            throw new IllegalArgumentException("Invalid source budget");
        Map<Long, Integer> chosen = new LinkedHashMap<>();
        Map<Long, Integer> counts = new HashMap<>();
        List<RagRetriever.Evidence> pool = new ArrayList<>();
        int depth = groups.stream().mapToInt(List::size).max().orElse(0);
        for (int j = 0; j < depth && pool.size() < budget; j++) {
            for (var group : groups) {
                if (group.size() <= j || pool.size() >= budget) continue;
                var e = group.get(j);
                var doc = e.hit().document();
                if (chosen.containsKey(doc.id()) || counts.getOrDefault(doc.questionId(), 0) >= 2)
                    continue;
                chosen.put(doc.id(), pool.size());
                counts.merge(doc.questionId(), 1, Integer::sum);
                pool.add(e);
            }
        }
        var indices =
                groups.stream()
                        .map(
                                group ->
                                        group.stream()
                                                .map(e -> chosen.get(e.hit().document().id()))
                                                .filter(Objects::nonNull)
                                                .distinct()
                                                .toList())
                        .toList();
        return new Selection(List.copyOf(pool), indices);
    }
}
