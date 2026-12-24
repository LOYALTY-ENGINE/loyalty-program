package com.yowyob.loyalty.infrastructure.kernelcore.adapter;

import com.yowyob.loyalty.domain.plan.model.PlanLimits;
import com.yowyob.loyalty.domain.plan.port.out.PlanLimitsPort;
import com.yowyob.loyalty.domain.shared.model.TenantId;
import com.yowyob.loyalty.infrastructure.kernelcore.dto.KernelApiResponse;
import com.yowyob.loyalty.infrastructure.kernelcore.dto.KernelClientContextDto;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Plan de l'organisation, lu sur GET /api/client-applications/me.
 *
 * <p>Gardé deux minutes, le cahier des plans interdisant plus de quelques minutes. Noyau
 * indisponible : on conserve le dernier plan connu plutôt que de bloquer les commerçants.
 */
public class KernelCorePlanAdapter implements PlanLimitsPort {

    private static final Logger log = LoggerFactory.getLogger(KernelCorePlanAdapter.class);

    private static final Duration FRESHNESS = Duration.ofMinutes(2);
    private static final Duration TIMEOUT = Duration.ofSeconds(3);
    private static final ParameterizedTypeReference<KernelApiResponse<KernelClientContextDto>> CONTEXT_TYPE =
            new ParameterizedTypeReference<>() {};

    private record Cached(PlanLimits plan, Instant readAt) {}

    private final WebClient kernelCoreWebClient;
    private final Map<TenantId, Cached> cache = new ConcurrentHashMap<>();

    public KernelCorePlanAdapter(WebClient kernelCoreWebClient) {
        this.kernelCoreWebClient = kernelCoreWebClient;
    }

    @Override
    public Mono<PlanLimits> currentPlan(TenantId tenantId) {
        return Mono.defer(() -> {
            Cached cached = cache.get(tenantId);
            Instant now = Instant.now();
            if (cached != null && cached.readAt().plus(FRESHNESS).isAfter(now)) {
                return Mono.just(cached.plan());
            }
            return read(tenantId)
                    .onErrorResume(e -> {
                        log.warn("Plan de {} illisible, dernier état conservé : {}", tenantId.value(), e.toString());
                        return Mono.just(cached != null ? cached.plan() : PlanLimits.unknown());
                    })
                    .doOnNext(plan -> cache.put(tenantId, new Cached(plan, now)));
        });
    }

    private Mono<PlanLimits> read(TenantId tenantId) {
        return kernelCoreWebClient.get()
                .uri("/api/client-applications/me")
                .header("X-Organization-Id", tenantId.value().toString())
                .retrieve()
                .bodyToMono(CONTEXT_TYPE)
                .timeout(TIMEOUT)
                .map(response -> toPlan(tenantId, response.getData()))
                .defaultIfEmpty(PlanLimits.unknown());
    }

    private static PlanLimits toPlan(TenantId tenantId, KernelClientContextDto context) {
        if (context == null || context.plan() == null) {
            return PlanLimits.unknown();
        }
        // La clé sert plusieurs organisations : ne jamais appliquer à l'une le plan d'une autre.
        if (!tenantId.value().equals(context.organizationId())) {
            log.warn("Le noyau a rendu le plan de {} au lieu de {} : ignoré", context.organizationId(), tenantId.value());
            return PlanLimits.unknown();
        }
        KernelClientContextDto.Plan plan = context.plan();
        PlanLimits month = PlanLimits.unknown();
        return new PlanLimits(
                plan.name() != null ? plan.name() : String.valueOf(plan.code()),
                plan.periodStart() != null ? plan.periodStart() : month.periodStart(),
                plan.periodEnd() != null ? plan.periodEnd() : month.periodEnd(),
                toLimits(plan.limits()));
    }

    private static Map<String, Long> toLimits(Map<String, Object> raw) {
        Map<String, Long> limits = new HashMap<>();
        if (raw != null) {
            raw.forEach((key, value) -> {
                switch (value) {
                    case null -> limits.put(key, null);
                    case Number number -> limits.put(key, number.longValue());
                    case Boolean open -> limits.put(key, open ? null : 0L);
                    default -> log.warn("Limite {} illisible : {}", key, value);
                }
            });
        }
        return limits;
    }
}
