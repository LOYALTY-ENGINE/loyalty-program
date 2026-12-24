package com.yowyob.loyalty.domain.wallet.model;

import com.yowyob.loyalty.domain.shared.model.TenantId;
import com.yowyob.loyalty.domain.shared.model.UserId;

import java.math.BigDecimal;

/**
 * Demande d'ouverture d'un paiement auprès de la passerelle.
 *
 * @param tenantId  organisation qui encaisse
 * @param memberId  membre dont le wallet sera crédité, pour le ramener sur sa fiche après paiement
 * @param reference référence unique de l'achat, que la passerelle nous rendra à la relecture
 */
public record PaymentOrderRequest(
    TenantId tenantId,
    UserId memberId,
    BigDecimal amount,
    String currency,
    String description,
    String reference
) {}
