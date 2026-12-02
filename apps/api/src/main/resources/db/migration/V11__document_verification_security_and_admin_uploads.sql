-- Background Document Verification Checks, Admin-on-Behalf Uploads & Multi-Layer Encryption Metadata

ALTER TABLE document_record
    ADD COLUMN IF NOT EXISTS uploaded_by_user_id UUID REFERENCES user_account(id),
    ADD COLUMN IF NOT EXISTS uploaded_on_behalf BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN IF NOT EXISTS verification_status VARCHAR(40) NOT NULL DEFAULT 'PENDING_VERIFICATION',
    ADD COLUMN IF NOT EXISTS verification_flag VARCHAR(60) NOT NULL DEFAULT 'BACKGROUND_CHECK_PENDING',
    ADD COLUMN IF NOT EXISTS verification_score INTEGER NOT NULL DEFAULT 0,
    ADD COLUMN IF NOT EXISTS verification_summary TEXT,
    ADD COLUMN IF NOT EXISTS verification_checks JSONB NOT NULL DEFAULT '{}'::jsonb,
    ADD COLUMN IF NOT EXISTS verification_checked_at TIMESTAMPTZ,
    ADD COLUMN IF NOT EXISTS is_encrypted BOOLEAN NOT NULL DEFAULT TRUE,
    ADD COLUMN IF NOT EXISTS encryption_version VARCHAR(120) NOT NULL DEFAULT 'PBKDF2-SHA512+HKDF-SHA512+CHACHA20-POLY1305+AES256-GCM+HMAC-SHA512';

DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint WHERE conname = 'chk_document_verification_status'
    ) THEN
        ALTER TABLE document_record
            ADD CONSTRAINT chk_document_verification_status
            CHECK (verification_status IN ('PENDING_VERIFICATION', 'SCANNING', 'VERIFIED', 'FLAGGED', 'REJECTED'));
    END IF;
END $$;

UPDATE document_record
SET verification_status = CASE WHEN verified_at IS NOT NULL THEN 'VERIFIED' ELSE 'PENDING_VERIFICATION' END,
    verification_flag   = CASE WHEN verified_at IS NOT NULL THEN 'VERIFIED_AUTHENTIC' ELSE 'BACKGROUND_CHECK_PENDING' END,
    verification_score  = CASE WHEN verified_at IS NOT NULL THEN 95 ELSE 0 END,
    verification_checked_at = verified_at
WHERE verification_checked_at IS NULL;

CREATE INDEX IF NOT EXISTS idx_document_record_verification
    ON document_record (society_id, verification_status, unit_id);
