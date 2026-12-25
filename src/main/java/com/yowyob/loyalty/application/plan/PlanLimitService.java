package com.yowyob.loyalty.application.plan;

import com.yowyob.loyalty.domain.plan.exception.PlanLimitReachedException;
import com.yowyob.loyalty.domain.plan.model.CounterUsage;
import com.yowyob.loyalty.domain.plan.model.PlanCounter;
import com.yowyob.loyalty.domain.plan.model.PlanLimits;
import com.yowyob.loyalty.domain.plan.port.out.PlanLimitsPort;
import com.yowyob.loyalty.domain.plan.port.out.UsageRepository;
import com.yowyob.loyalty.domain.shared.model.TenantId;
import com.yowyob.loyalty.domain.shared.model.UserId;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.reactive.TransactionalOperator;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.util.List;

/** Compare la consommation d'une organisation aux limites de son plan. */
@Service
public class PlanLimitService {

    private static final Logger log = LoggerFactory.getLogger(PlanLimitService.class);

    private final PlanLimitsPort plans;
    private final UsageRepository usage;
    private final TransactionalOperator transaction;

    public PlanLimitService(PlanLimitsPort plans, UsageRepository usage, TransactionalOperator transaction) {
        this.plans = plans;
        this.usage = usage;
        this.transaction = transaction;
    }

    public record Usage(PlanLimits plan, List<CounterUsage> counters) {}

    public Mono<Usage> usage(TenantId tenantId) {
        return plans.currentPlan(tenantId)
                .flatMap(plan -> Flux.fromArray(PlanCounter.values())
                        .concatMap(counter -> usage.count(tenantId, counter, plan.periodStart())
                                .map(used -> new CounterUsage(counter, used, plan.limitOf(counter))))
                        .collectList()
                        .map(counters -> new Usage(plan, counters)));
    }

    /**
     * Exécute {@code creation} si le plan le permet, sinon {@link PlanLimitReachedException}.
     *
     * <p>Le verrou tient de la vérification à la fin de l'écriture : deux créations simultanées
     * ne peuvent pas passer ensemble au-dessus de la limite, même quand l'écriture utilise sa
     * propre connexion (dépôts bloquants du moteur de règles).
     */
    public <T> Mono<T> guard(TenantId tenantId, PlanCounter counter, Mono<T> creation) {
        return plans.currentPlan(tenantId).flatMap(plan -> {
            Long allowed = limit(tenantId, plan, counter);
            return allowed == null ? creation : guarded(tenantId, counter, plan, allowed, creation);
        });
    }

    /** Un membre déjà inscrit n'est jamais bloqué : seule une nouvelle inscription compte. */
    public <T> Mono<T> guardMember(TenantId tenantId, UserId memberId, Mono<T> action) {
        return plans.currentPlan(tenantId).flatMap(plan -> {
            Long allowed = limit(tenantId, plan, PlanCounter.MEMBERS);
            if (allowed == null) {
                return action;
            }
            return usage.memberExists(tenantId, memberId).flatMap(exists -> exists
                    ? action
                    : guarded(tenantId, PlanCounter.MEMBERS, plan, allowed, action));
        });
    }

    /** Compter ne doit jamais faire échouer l'événement, déjà traité. */
    public Mono<Void> recordEvent(TenantId tenantId) {
        return usage.recordEvent(tenantId).onErrorResume(e -> {
            log.warn("Événement non compté pour {} : {}", tenantId.value(), e.getMessage());
            return Mono.empty();
        });
    }

    private <T> Mono<T> guarded(TenantId tenantId, PlanCounter counter, PlanLimits plan, long allowed,
                                Mono<T> creation) {
        return transaction.transactional(usage.lock(tenantId, counter)
                .then(Mono.defer(() -> usage.count(tenantId, counter, plan.periodStart())))
                .flatMap(used -> used >= allowed
                        ? Mono.error(new PlanLimitReachedException(counter, used, allowed, plan.periodEnd()))
                        : creation));
    }

    private static Long limit(TenantId tenantId, PlanLimits plan, PlanCounter counter) {
        if (plan.isMissing(counter)) {
            log.warn("Le plan « {} » de {} ne renseigne pas {} : aucune limite appliquée",
                    plan.name(), tenantId.value(), counter.key());
        }
        return plan.limitOf(counter);
    }
}
