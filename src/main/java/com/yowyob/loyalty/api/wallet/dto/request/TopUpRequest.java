package com.yowyob.loyalty.api.wallet.dto.request;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import java.math.BigDecimal;

/** Le moyen de paiement est choisi par le payeur sur la page de paiement Yowyob. */
public record TopUpRequest(
    @NotNull @Positive @Digits(integer = 15, fraction = 2) BigDecimal amount,
    String idempotencyKey
) {}
