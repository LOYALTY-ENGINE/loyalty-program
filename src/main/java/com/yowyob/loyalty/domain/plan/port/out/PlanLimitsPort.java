package com.yowyob.loyalty.domain.plan.port.out;

import com.yowyob.loyalty.domain.plan.model.PlanLimits;
import com.yowyob.loyalty.domain.shared.model.TenantId;
import reactor.core.publisher.Mono;

/** Le noyau est la seule source du plan. */
public interface PlanLimitsPort {

    /** Ne tombe jamais en erreur : à défaut de réponse, {@link PlanLimits#unknown()}. */
    Mono<PlanLimits> currentPlan(TenantId tenantId);
}
