--liquibase formatted sql

--changeset yowyob:029-create-plan-event-usage
-- ============================================================
-- V029 — Événements traités par organisation (compteur loyalty.events.per_month)
-- Un cumul par heure : la fenêtre de comptage est donnée par le plan du noyau et peut
-- commencer n'importe quel jour, un cumul par mois civil ne suffirait pas.
-- ============================================================

CREATE TABLE IF NOT EXISTS plan_event_usage (
    tenant_id   UUID        NOT NULL,
    hour        TIMESTAMPTZ NOT NULL,
    used        BIGINT      NOT NULL DEFAULT 0,
    PRIMARY KEY (tenant_id, hour)
);
