package com.yowyob.loyalty.infrastructure.kernelcore.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/** Session de paiement telle que renvoyée par GET /api/payments/checkout-sessions/{id}. */
@JsonIgnoreProperties(ignoreUnknown = true)
public record KernelCheckoutSession(
    String id,
    String status,
    BigDecimal amount,
    String currency,
    String reference,
    UUID merchantOrganizationId,
    Instant expiresAt
) {
    /** Réponse de création : la session et la page de paiement à ouvrir. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Created(KernelCheckoutSession session, String checkoutUrl) {}
}
