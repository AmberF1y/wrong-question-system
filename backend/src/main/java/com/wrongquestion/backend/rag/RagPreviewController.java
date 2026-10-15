package com.wrongquestion.backend.rag;

import jakarta.validation.Valid;

import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/rag/retrieval")
public class RagPreviewController {
    private final RagPreviewService service;

    public RagPreviewController(RagPreviewService service) {
        this.service = service;
    }

    @PostMapping("/preview")
    public RagDtos.Preview preview(@RequestBody @Valid RagDtos.PreviewInput input) {
        return service.preview(input);
    }
}
