package com.wrongquestion.backend.rag;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.wrongquestion.backend.ai.AiException;

import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.*;

class RagPreviewServiceTest {
    @Test
    void boundsTemporaryChunksWithoutWritingThePersistentIndex() {
        var index = mock(RagIndexService.class);
        var config =
                new RagProperties(
                        "unused", false, "", 1, 100, 100, 900, 100, 6, 16, 3, .45, null, null, null,
                        false, false, "", -1, null, "", "", false, 4096, false, false);
        var question =
                new RagIndexService.Question(
                        1,
                        "长解析",
                        "408",
                        List.of("链表"),
                        "hash",
                        LocalDateTime.of(2026, 10, 15, 0, 0),
                        "ACTIVE");
        when(index.questions(null, null)).thenReturn(List.of(question));
        when(index.split("长解析")).thenReturn(Collections.nCopies(101, "片段"));
        var service = new RagPreviewService(index, new RagRetriever(), config);
        var error =
                assertThrows(
                        AiException.class,
                        () -> service.preview(new RagDtos.PreviewInput("链表", null, null, null, 5)));
        assertEquals("RAG_CHUNK_LIMIT", error.getCode());
        assertEquals(413, error.getStatus());
        verify(index).questions(null, null);
        verify(index).split("长解析");
        verifyNoMoreInteractions(index);
    }
}
