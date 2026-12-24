-- Verification uses the same billing and cancellation ledger as generation.
ALTER TABLE rag_call_record
    DROP CHECK chk_rag_call_purpose_v6,
    ADD CONSTRAINT chk_rag_call_purpose_v7 CHECK (purpose IN ('EMBEDDING','RERANK','GENERATION','VERIFICATION'));
