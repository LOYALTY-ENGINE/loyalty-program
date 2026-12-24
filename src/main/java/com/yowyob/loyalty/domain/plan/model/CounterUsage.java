package com.yowyob.loyalty.domain.plan.model;

/** @param allowed limite du plan ; nulle quand il n'y en a pas */
public record CounterUsage(PlanCounter counter, long used, Long allowed) {}
