package com.yowyob.loyalty.domain.wallet.port.out;

import com.yowyob.loyalty.domain.wallet.model.PaymentRequest;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.time.Instant;
import java.util.UUID;

public interface PaymentRequestRepository {
    Mono<PaymentRequest> save(PaymentRequest request);
    Mono<PaymentRequest> findByExternalRef(String externalRef);
    Mono<PaymentRequest> findById(UUID id);
    /** Recharges non réglées dont la fenêtre de paiement s'est fermée dans l'intervalle donné. */
    Flux<PaymentRequest> findUnsettledTopUps(Instant expiredAfter, Instant expiredBefore);
    Mono<PaymentRequest> update(PaymentRequest request);
}
