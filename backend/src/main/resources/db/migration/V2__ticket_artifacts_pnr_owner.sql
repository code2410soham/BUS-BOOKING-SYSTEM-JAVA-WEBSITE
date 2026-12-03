-- Add PNR reference and owner username to ticket_artifacts for Supabase/Neon tracking
ALTER TABLE ticket_artifacts ADD COLUMN IF NOT EXISTS pnr VARCHAR(64) NOT NULL DEFAULT '';
ALTER TABLE ticket_artifacts ADD COLUMN IF NOT EXISTS owner_username VARCHAR(100) NOT NULL DEFAULT '';

CREATE INDEX IF NOT EXISTS idx_ticket_artifacts_pnr ON ticket_artifacts (pnr);
CREATE INDEX IF NOT EXISTS idx_ticket_artifacts_owner ON ticket_artifacts (owner_username);
