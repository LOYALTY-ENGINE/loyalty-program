package com.yowyob.loyalty.infrastructure.kernelcore.adapter;

import com.yowyob.loyalty.domain.wallet.model.PaymentStatus;

/**
 * Traduit le statut d'une session de paiement Kernel Core.
 *
 * <p>Seul {@code PAID} vaut encaissement. Un libellé inconnu reste {@link PaymentStatus#PENDING} :
 * le wallet n'est pas crédité et la prochaine relecture tranchera.
 */
public final class KernelPaymentStatusMapper {

    private KernelPaymentStatusMapper() {}

    public static PaymentStatus map(String rawStatus) {
        return switch (rawStatus == null ? "" : rawStatus) {
            case "PAID" -> PaymentStatus.COMPLETED;
            case "CANCELLED" -> PaymentStatus.CANCELLED;
            case "EXPIRED" -> PaymentStatus.EXPIRED;
            default -> PaymentStatus.PENDING;
        };
    }
}
