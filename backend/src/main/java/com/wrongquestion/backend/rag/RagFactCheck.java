package com.wrongquestion.backend.rag;

import com.wrongquestion.backend.rag.RagDtos.Source;

import java.util.*;
import java.util.regex.Pattern;

/** Evidence is restricted to cited excerpts. Retrieval scores and question IDs are not proof. */
public final class RagFactCheck {
    private RagFactCheck() {}

    public enum Decision {
        SUPPORTED,
        CONTRADICTED,
        INCOMPLETE,
        UNSUPPORTED,
        INVALID_FORMULA
    }

    public record Vote(Decision decision, Long input, Long output) {}

    public record Evidence(String reference, String content) {}

    public record Review(List<String> questions, String draft, List<Evidence> evidence) {}

    private static final Pattern WRONG = Pattern.compile("(?s)\\n我的错误答案：.*?(?=\\n正确答案：|\\z)");
    private static final Pattern REASON = Pattern.compile("(?s)\\n错误原因：.*");
    private static final Pattern MISTAKE =
            Pattern.compile("错因|错在|哪里错|为什么错|错了|误解|错答|错误答案|错误原因|易错|我的答案|我选|当时");
    private static final Pattern CONTROL = Pattern.compile("[\\x00-\\x09\\x0B\\x0C\\x0E-\\x1F]");
    private static final Pattern NUMBER = Pattern.compile("(?<![\\d.])[-+]?\\d+(?:\\.\\d+)?%?");
    private static final Pattern NUMERIC_ANSWER = Pattern.compile("(?m)^正确答案：\\s*\\$?[-+]?\\d");

    public static String positiveText(String query, String content) {
        if (MISTAKE.matcher(query).find()) return content;
        return REASON.matcher(WRONG.matcher(content).replaceFirst("")).replaceFirst("");
    }

    public static Review review(
            List<String> questions, RagModelClient.Answer answer, List<Source> sources) {
        String query = String.join("\n", questions);
        var relevant =
                sources.stream()
                        .filter(s -> answer.citations().contains(s.reference()))
                        .map(s -> new Evidence(s.reference(), positiveText(query, s.excerpt())))
                        .toList();
        return new Review(questions, answer.text(), relevant);
    }

    /** Fast vetoes do not consume another request. Unknown cases go to semantic review. */
    public static Optional<Decision> veto(
            Review data, List<List<Integer>> refs, List<Source> sources) {
        String text = data.draft();
        if (CONTROL.matcher(text).find() || unbalanced(text))
            return Optional.of(Decision.INVALID_FORMULA);
        if (data.evidence().isEmpty()) return Optional.of(Decision.UNSUPPORTED);
        if (refs.size() != data.questions().size()) return Optional.of(Decision.INCOMPLETE);
        Set<String> cited = new HashSet<>();
        for (var e : data.evidence()) cited.add(e.reference());
        for (var group : refs)
            if (group.stream().noneMatch(i -> cited.contains(sources.get(i).reference())))
                return Optional.of(Decision.INCOMPLETE);
        String body = text.replaceAll("\\[S[0-9]+\\]", "").strip();
        if (body.isEmpty()
                || data.questions().stream().anyMatch(q -> q.strip().equals(body))
                || body.endsWith("？")
                || body.endsWith("?")) return Optional.of(Decision.INCOMPLETE);
        // A literal not present in the question or evidence is unsafe for direct numeric answers.
        if (data.evidence().stream().anyMatch(e -> NUMERIC_ANSWER.matcher(e.content()).find())) {
            Set<String> known = new HashSet<>();
            for (var e : data.evidence()) collectNumbers(known, e.content());
            for (var q : data.questions()) collectNumbers(known, q);
            var numbers = NUMBER.matcher(body.replaceAll("(?m)^第[1-3]问 ", ""));
            while (numbers.find())
                if (!known.contains(numbers.group())) return Optional.of(Decision.UNSUPPORTED);
        }
        return Optional.empty();
    }

    private static void collectNumbers(Set<String> known, String text) {
        var numbers = NUMBER.matcher(text);
        while (numbers.find()) known.add(numbers.group());
    }

    private static boolean unbalanced(String text) {
        int delimiters = 0;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '\\') {
                i++;
                continue;
            }
            if (c == '$') delimiters++;
        }
        return delimiters % 2 != 0;
    }
}
