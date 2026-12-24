-- Reuse the same quota reservation, attempt counter and recovery as embedding and chat.
ALTER TABLE rag_call_record
    DROP CHECK chk_rag_call_purpose,
    ADD CONSTRAINT chk_rag_call_purpose_v6 CHECK (purpose IN ('EMBEDDING','RERANK','GENERATION'));
