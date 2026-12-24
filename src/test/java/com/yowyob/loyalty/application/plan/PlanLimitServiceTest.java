package com.yowyob.loyalty.application.plan;

import com.yowyob.loyalty.domain.plan.exception.PlanLimitReachedException;
import com.yowyob.loyalty.domain.plan.model.PlanCounter;
import com.yowyob.loyalty.domain.plan.model.PlanLimits;
import com.yowyob.loyalty.domain.plan.port.out.PlanLimitsPort;
import com.yowyob.loyalty.domain.plan.port.out.UsageRepository;
import com.yowyob.loyalty.domain.shared.model.TenantId;
import com.yowyob.loyalty.domain.shared.model.UserId;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.reactive.TransactionalOperator;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class PlanLimitServiceTest {

    private static final TenantId TENANT = TenantId.of(UUID.randomUUID());
    private static final UserId MEMBER = UserId.of(UUID.randomUUID());
    private static final Instant START = Instant.parse("2026-12-10T00:00:00Z");
    private static final Instant END = Instant.parse("2027-01-10T00:00:00Z");

    private final PlanLimitsPort plans = mock();
    private final UsageRepository usage = mock();
    private final TransactionalOperator transaction = mock();
    private final PlanLimitService service = new PlanLimitService(plans, usage, transaction);

    @BeforeEach
    void setUp() {
        when(transaction.transactional(any(Mono.class))).thenAnswer(call -> call.getArgument(0));
        when(usage.lock(any(), any())).thenReturn(Mono.empty());
    }

    private void plan(PlanCounter counter, Long limit) {
        Map<String, Long> limits = new HashMap<>();
        limits.put(counter.key(), limit);
        when(plans.currentPlan(TENANT)).thenReturn(Mono.just(new PlanLimits("Pro", START, END, limits)));
    }

    private void used(PlanCounter counter, long value) {
        when(usage.count(TENANT, counter, START)).thenReturn(Mono.just(value));
    }

    @Test
    void allowsTheLastUnitThenRefuses() {
        plan(PlanCounter.RULES, 5L);
        used(PlanCounter.RULES, 4);
        StepVerifier.create(service.guard(TENANT, PlanCounter.RULES, Mono.just("ok")))
                .expectNext("ok").verifyComplete();
        verify(usage).lock(TENANT, PlanCounter.RULES);

        used(PlanCounter.RULES, 5);
        StepVerifier.create(service.guard(TENANT, PlanCounter.RULES, Mono.error(new AssertionError("créé"))))
                .verifyErrorSatisfies(e -> {
                    PlanLimitReachedException refusal = (PlanLimitReachedException) e;
                    assertThat(refusal.getUsed()).isEqualTo(5);
                    assertThat(refusal.getAllowed()).isEqualTo(5);
                    assertThat(refusal.getPeriodEnd()).isEqualTo(END);
                });
    }

    /** Plan rétrogradé : on refuse les créations suivantes, sans rien supprimer. */
    @Test
    void refusesWhenAlreadyAboveANewLowerLimit() {
        plan(PlanCounter.CAMPAIGNS, 2L);
        used(PlanCounter.CAMPAIGNS, 9);
        StepVerifier.create(service.guard(TENANT, PlanCounter.CAMPAIGNS, Mono.just("ok")))
                .verifyError(PlanLimitReachedException.class);
    }

    @Test
    void doesNotLimitWhenUnlimitedMissingOrUnknown() {
        plan(PlanCounter.RULES, null);
        StepVerifier.create(service.guard(TENANT, PlanCounter.RULES, Mono.just("ok"))).expectNext("ok").verifyComplete();
        StepVerifier.create(service.guard(TENANT, PlanCounter.PROMOS, Mono.just("ok"))).expectNext("ok").verifyComplete();
        when(plans.currentPlan(TENANT)).thenReturn(Mono.just(PlanLimits.unknown()));
        StepVerifier.create(service.guard(TENANT, PlanCounter.RULES, Mono.just("ok"))).expectNext("ok").verifyComplete();
        verify(usage, never()).count(any(), any(), any());
    }

    @Test
    void blocksNewMembersButNeverExistingOnes() {
        plan(PlanCounter.MEMBERS, 100L);
        used(PlanCounter.MEMBERS, 100);
        when(usage.memberExists(TENANT, MEMBER)).thenReturn(Mono.just(true));
        StepVerifier.create(service.guardMember(TENANT, MEMBER, Mono.just("ok"))).expectNext("ok").verifyComplete();

        when(usage.memberExists(TENANT, MEMBER)).thenReturn(Mono.just(false));
        StepVerifier.create(service.guardMember(TENANT, MEMBER, Mono.just("ok")))
                .verifyError(PlanLimitReachedException.class);
    }

    @Test
    void aCountingFailureNeverFailsTheEvent() {
        when(usage.recordEvent(TENANT)).thenReturn(Mono.error(new IllegalStateException("base")));
        StepVerifier.create(service.recordEvent(TENANT)).verifyComplete();
    }

    @Test
    void reportsEveryCounterWithinThePlanWindow() {
        plan(PlanCounter.EVENTS_PER_MONTH, 500L);
        when(usage.count(eq(TENANT), any(), eq(START))).thenReturn(Mono.just(7L));
        StepVerifier.create(service.usage(TENANT)).assertNext(report -> {
            assertThat(report.counters()).hasSize(PlanCounter.values().length);
            assertThat(report.counters()).filteredOn(c -> c.counter() == PlanCounter.EVENTS_PER_MONTH)
                    .singleElement().satisfies(c -> assertThat(c.allowed()).isEqualTo(500));
        }).verifyComplete();
    }
}
