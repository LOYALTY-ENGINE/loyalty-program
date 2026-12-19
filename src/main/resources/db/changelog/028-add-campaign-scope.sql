--liquibase formatted sql

--changeset yowyob:028-add-campaign-scope
-- ============================================================
-- V028 — Generic scoping (scope_type, scope_id) for campaigns
-- Reusable by any integrating platform (e.g. ORGANIZER/EVENT, VENDOR/PRODUCT, CITY/ZONE).
-- Existing rows default to scope_type = 'TENANT', scope_id = NULL.
-- ============================================================

ALTER TABLE campaigns
    ADD COLUMN IF NOT EXISTS scope_type VARCHAR(50) NOT NULL DEFAULT 'TENANT',
    ADD COLUMN IF NOT EXISTS scope_id   VARCHAR(255) NULL;

CREATE INDEX IF NOT EXISTS idx_campaigns_scope
    ON campaigns (tenant_id, scope_type, scope_id);
