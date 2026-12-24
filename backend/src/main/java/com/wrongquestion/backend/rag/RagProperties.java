package com.wrongquestion.backend.rag;

import jakarta.validation.constraints.*;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

import java.math.BigDecimal;

@Validated
@ConfigurationProperties("app.rag")
public record RagProperties(
        @NotBlank @Size(max = 100) String model,
        boolean embeddingEnabled,
        @Size(max = 100) String embeddingModel,
        @Min(1) @Max(4) int concurrency,
        @Min(100) @Max(10000) int maxQuestions,
        @Min(100) @Max(20000) int maxChunks,
        @Min(300) @Max(1200) int chunkSize,
        @Min(0) @Max(200) int chunkOverlap,
        @Min(1) @Max(8) int topK,
        @Min(1) @Max(32) int embeddingBatchSize,
        @Min(1) @Max(5) int embeddingBatchesPerRequest,
        @DecimalMin("0") @DecimalMax("1") double minimumSimilarity,
        @DecimalMin("0") BigDecimal inputPricePerMillion,
        @DecimalMin("0") BigDecimal outputPricePerMillion,
        @DecimalMin("0") BigDecimal embeddingPricePerMillion,
        boolean evidenceGateEnabled,
        boolean rerankEnabled,
        @Size(max = 100) String rerankModel,
        @DecimalMin("-1000") @DecimalMax("1000") double rerankMinimumScore,
        @DecimalMin("0") BigDecimal rerankPricePerMillion,
        String localEmbeddingUrl,
        String localRerankUrl,
        boolean groundedAnswerEnabled,
        @Min(64) @Max(4096) @DefaultValue("4096") int maxAnswerTokens,
        boolean decompositionEnabled,
        boolean factCheckEnabled) {
    @AssertTrue(message = "启用重排须配置模型名和有效分数门槛")
    public boolean isRerankConfigured() {
        return !rerankEnabled
                || (rerankModel != null
                        && !rerankModel.isBlank()
                        && Double.isFinite(rerankMinimumScore));
    }

    @AssertTrue(message = "本机推理地址须使用 http://127.0.0.1:端口/v1")
    public boolean isLocalEndpointValid() {
        return local(localEmbeddingUrl) && local(localRerankUrl);
    }

    private static boolean local(String url) {
        if (url == null || url.isBlank()) return true;
        if (!url.matches("http://127[.]0[.]0[.]1:[1-9][0-9]{0,4}/v1/?")) return false;
        return java.net.URI.create(url).getPort() <= 65535;
    }
}
