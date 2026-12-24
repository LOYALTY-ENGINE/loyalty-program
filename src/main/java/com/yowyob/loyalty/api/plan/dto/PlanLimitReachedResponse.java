package com.yowyob.loyalty.api.plan.dto;

import com.yowyob.loyalty.domain.plan.exception.PlanLimitReachedException;

import java.time.Instant;

/**
 * Corps du 402 fixé par le cahier des plans. {@code status} et {@code detail} s'y ajoutent pour
 * les clients qui lisent nos erreurs au format habituel.
 */
public record PlanLimitReachedResponse(
    String error, String limit, long used, long allowed, Instant periodEnd, String message,
    int status, String detail
) {
    public static PlanLimitReachedResponse from(PlanLimitReachedException ex) {
        return new PlanLimitReachedResponse("plan_limit_reached", ex.getCounter().key(), ex.getUsed(),
                ex.getAllowed(), ex.getPeriodEnd(), ex.getMessage(), 402, ex.getMessage());
    }
}
