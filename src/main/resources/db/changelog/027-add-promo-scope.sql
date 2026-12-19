--liquibase formatted sql

--changeset yowyob:027-add-promo-scope splitStatements:false
-- ============================================================
-- V027 — Generic scoping (scope_type, scope_id) for promo_campaigns
-- Reusable by any integrating platform (e.g. ORGANIZER/EVENT, VENDOR/PRODUCT, CITY/ZONE).
-- Existing rows default to scope_type = 'TENANT', scope_id = NULL.
-- ============================================================

ALTER TABLE promo_campaigns
    ADD COLUMN IF NOT EXISTS scope_type VARCHAR(50) NOT NULL DEFAULT 'TENANT',
    ADD COLUMN IF NOT EXISTS scope_id   VARCHAR(255) NULL;

DO $$
DECLARE
    constraint_name text;
BEGIN
    SELECT c.conname INTO constraint_name
    FROM pg_constraint c
    JOIN pg_class t ON c.conrelid = t.oid
    WHERE t.relname = 'promo_campaigns'
      AND c.contype = 'u'
      AND array_length(c.conkey, 1) = 2
      AND EXISTS (
          SELECT 1 FROM pg_attribute a
          WHERE a.attrelid = t.oid AND a.attnum = ANY(c.conkey) AND a.attname = 'tenant_id'
      )
      AND EXISTS (
          SELECT 1 FROM pg_attribute a
          WHERE a.attrelid = t.oid AND a.attnum = ANY(c.conkey) AND a.attname = 'code'
      );

    IF constraint_name IS NOT NULL THEN
        EXECUTE format('ALTER TABLE promo_campaigns DROP CONSTRAINT %I', constraint_name);
    END IF;
END $$;

CREATE UNIQUE INDEX IF NOT EXISTS uq_promo_campaigns_tenant_scope_code
    ON promo_campaigns (tenant_id, scope_type, COALESCE(scope_id, ''), code);

CREATE INDEX IF NOT EXISTS idx_promo_campaigns_scope
    ON promo_campaigns (tenant_id, scope_type, scope_id);
