package com.yowyob.loyalty.domain.plan.port.out;

import com.yowyob.loyalty.domain.plan.model.PlanCounter;
import com.yowyob.loyalty.domain.shared.model.TenantId;
import com.yowyob.loyalty.domain.shared.model.UserId;
import reactor.core.publisher.Mono;

import java.time.Instant;

public interface UsageRepository {

    /** @param periodStart début de la fenêtre, ignoré pour les compteurs d'objets */
    Mono<Long> count(TenantId tenantId, PlanCounter counter, Instant periodStart);

    Mono<Boolean> memberExists(TenantId tenantId, UserId memberId);

    Mono<Void> recordEvent(TenantId tenantId);

    /** Réserve le compteur jusqu'à la fin de la transaction en cours. */
    Mono<Void> lock(TenantId tenantId, PlanCounter counter);
}
