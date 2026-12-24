package com.yowyob.loyalty.api.plan.dto;

import com.yowyob.loyalty.application.plan.PlanLimitService.Usage;
import com.yowyob.loyalty.domain.plan.model.CounterUsage;

import java.time.Instant;
import java.util.List;

/** @param plan nom du plan ; nul tant que le noyau n'en a pas communiqué */
public record UsageResponse(String plan, Instant periodStart, Instant periodEnd, List<Counter> counters) {

    /** @param allowed nul : sans limite */
    public record Counter(String key, String label, String unit, String onExceed, long used, Long allowed) {
        static Counter from(CounterUsage usage) {
            var counter = usage.counter();
            return new Counter(counter.key(), counter.label(), counter.unit().name().toLowerCase(),
                    counter.onExceed().name().toLowerCase(), usage.used(), usage.allowed());
        }
    }

    public static UsageResponse from(Usage usage) {
        return new UsageResponse(usage.plan().name(), usage.plan().periodStart(), usage.plan().periodEnd(),
                usage.counters().stream().map(Counter::from).toList());
    }
}
