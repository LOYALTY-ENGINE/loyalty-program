package com.yowyob.loyalty.infrastructure.kernelcore.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

/** GET /api/client-applications/me, réduit au plan de l'organisation courante. */
@JsonIgnoreProperties(ignoreUnknown = true)
public record KernelClientContextDto(UUID organizationId, Plan plan) {

    /** Une limite vaut un nombre, un booléen (fonctionnalité) ou null (sans limite). */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Plan(String code, String name, Instant periodStart, Instant periodEnd, Map<String, Object> limits) {}
}
