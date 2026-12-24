package com.yowyob.loyalty.domain.wallet.model;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * Vue d'un paiement tel que la passerelle le connaît.
 *
 * @param rawStatus              libellé brut de la passerelle, conservé pour l'audit
 * @param reference              référence que nous avions fournie à l'ouverture
 * @param merchantOrganizationId organisation qui encaisse
 * @param redirectUrl            page de paiement ; nulle quand aucune action du payeur n'est requise
 */
public record PaymentOrder(
    String id,
    String rawStatus,
    PaymentStatus status,
    String reference,
    UUID merchantOrganizationId,
    String redirectUrl,
    BigDecimal amount,
    String currency,
    Instant expiresAt
) {}
