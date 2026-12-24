package com.yowyob.loyalty.domain.plan.exception;

import com.yowyob.loyalty.domain.plan.model.PlanCounter;

import java.time.Instant;

/** Le plan de l'organisation est au bout : ce n'est pas un défaut de droit. */
public class PlanLimitReachedException extends RuntimeException {

    private final PlanCounter counter;
    private final long used;
    private final long allowed;
    private final Instant periodEnd;

    public PlanLimitReachedException(PlanCounter counter, long used, long allowed, Instant periodEnd) {
        super(allowed == 0
                ? "Votre plan n'inclut pas « " + counter.label() + " »."
                : "Limite de votre plan atteinte pour « " + counter.label() + " » : " + used + " sur " + allowed + ".");
        this.counter = counter;
        this.used = used;
        this.allowed = allowed;
        this.periodEnd = periodEnd;
    }

    public PlanCounter getCounter() { return counter; }
    public long getUsed() { return used; }
    public long getAllowed() { return allowed; }
    public Instant getPeriodEnd() { return periodEnd; }
}
