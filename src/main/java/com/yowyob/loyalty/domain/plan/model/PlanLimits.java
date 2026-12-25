package com.yowyob.loyalty.domain.plan.model;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

/**
 * Plan d'une organisation tel que le noyau le donne, fenêtre comprise.
 *
 * @param name   nom du plan ; nul tant que le noyau n'en a pas communiqué
 * @param limits valeur par clé ; une valeur nulle veut dire « sans limite »
 */
public record PlanLimits(String name, Instant periodStart, Instant periodEnd, Map<String, Long> limits) {

    public PlanLimits {
        limits = Collections.unmodifiableMap(new HashMap<>(limits));
    }

    /** Plan inconnu : rien n'est limité, et l'on compte par mois civil. */
    public static PlanLimits unknown() {
        LocalDate month = LocalDate.now(ZoneOffset.UTC).withDayOfMonth(1);
        return new PlanLimits(null,
                month.atStartOfDay(ZoneOffset.UTC).toInstant(),
                month.plusMonths(1).atStartOfDay(ZoneOffset.UTC).toInstant(),
                Map.of());
    }

    public boolean isKnown() {
        return name != null;
    }

    /** Clé absente alors que le plan est connu : l'administrateur ne l'a pas renseignée. */
    public boolean isMissing(PlanCounter counter) {
        return isKnown() && !limits.containsKey(counter.key());
    }

    /** Nul : sans limite, ou limite non renseignée. */
    public Long limitOf(PlanCounter counter) {
        return limits.get(counter.key());
    }
}
