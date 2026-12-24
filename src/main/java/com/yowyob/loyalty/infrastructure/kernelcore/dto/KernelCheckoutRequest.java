package com.yowyob.loyalty.infrastructure.kernelcore.dto;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

/** Corps de POST /api/payments/checkout-sessions. */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record KernelCheckoutRequest(
    UUID merchantOrganizationId,
    List<Item> items,
    String currency,
    String reference,
    String returnUrl,
    String webhookUrl
) {
    public record Item(String label, int quantity, BigDecimal unitAmount) {}
}
