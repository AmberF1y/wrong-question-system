package com.wrongquestion.backend.rag;

import java.util.*;

/** Shared by indexing, read-only preview and the offline benchmark. */
public final class RagChunker {
    private RagChunker() {}

    public static List<String> split(String text, int size, int requestedOverlap) {
        if (size < 2 || requestedOverlap < 0)
            throw new IllegalArgumentException("Invalid chunk settings");
        int overlap = Math.min(requestedOverlap, size / 3);
        List<String> result = new ArrayList<>();
        for (int start = 0; start < text.length(); ) {
            int end = Math.min(text.length(), start + size);
            if (end < text.length() && Character.isHighSurrogate(text.charAt(end - 1))) end--;
            result.add(text.substring(start, end));
            if (end == text.length()) break;
            start = end - overlap;
            if (start > 0 && Character.isLowSurrogate(text.charAt(start))) start++;
        }
        return List.copyOf(result);
    }
}
