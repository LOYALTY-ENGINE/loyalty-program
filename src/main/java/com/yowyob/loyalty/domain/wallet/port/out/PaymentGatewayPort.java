package com.yowyob.loyalty.domain.wallet.port.out;

import com.yowyob.loyalty.domain.shared.model.TenantId;
import com.yowyob.loyalty.domain.wallet.model.PaymentOrder;
import com.yowyob.loyalty.domain.wallet.model.PaymentOrderRequest;
import reactor.core.publisher.Mono;

/**
 * Passerelle d'encaissement. Implémentée par l'adaptateur Kernel Core
 * (/api/payments/checkout-sessions) et par un stub en local.
 */
public interface PaymentGatewayPort {

    /** Ouvre un paiement. La réponse porte l'URL de la page à présenter au payeur. */
    Mono<PaymentOrder> initiate(PaymentOrderRequest request);

    /** Relit l'état du paiement : seule source de vérité avant de créditer. */
    Mono<PaymentOrder> fetch(TenantId tenantId, String orderId);
}
