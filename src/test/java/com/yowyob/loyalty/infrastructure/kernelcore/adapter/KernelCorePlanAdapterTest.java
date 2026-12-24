package com.yowyob.loyalty.infrastructure.kernelcore.adapter;

import com.yowyob.loyalty.domain.plan.model.PlanCounter;
import com.yowyob.loyalty.domain.plan.model.PlanLimits;
import com.yowyob.loyalty.domain.shared.model.TenantId;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;
import reactor.netty.DisposableServer;
import reactor.netty.http.server.HttpServer;

import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

/** Contrat du cahier des plans, section 3.1. */
class KernelCorePlanAdapterTest {

    private static final TenantId TENANT = TenantId.of(UUID.randomUUID());

    private final AtomicInteger calls = new AtomicInteger();
    private DisposableServer server;

    @AfterEach
    void stop() {
        if (server != null) server.disposeNow();
    }

    private KernelCorePlanAdapter answering(int status, String json) {
        server = HttpServer.create().port(0).route(routes -> routes.get("/api/client-applications/me", (req, res) -> {
            calls.incrementAndGet();
            return res.status(status).header("Content-Type", "application/json").sendString(Mono.just(json));
        })).bindNow();
        return new KernelCorePlanAdapter(WebClient.create("http://localhost:" + server.port()));
    }

    private static String context(UUID organizationId) {
        return """
                {"success":true,"data":{"clientId":"x","organizationId":"%s","plan":{
                  "code":"LOYALTY_PRO","name":"Loyalty Pro",
                  "periodStart":"2026-12-10T00:00:00Z","periodEnd":"2027-01-10T00:00:00Z",
                  "limits":{"loyalty.members":1000,"loyalty.rules":null,"loyalty.referral":false}}}}
                """.formatted(organizationId);
    }

    @Test
    void readsLimitsAndKeepsThemForAWhile() {
        KernelCorePlanAdapter adapter = answering(200, context(TENANT.value()));
        PlanLimits plan = adapter.currentPlan(TENANT).block();
        adapter.currentPlan(TENANT).block();

        assertThat(plan.name()).isEqualTo("Loyalty Pro");
        assertThat(plan.periodStart()).isEqualTo(Instant.parse("2026-12-10T00:00:00Z"));
        assertThat(plan.limitOf(PlanCounter.MEMBERS)).isEqualTo(1000);
        assertThat(plan.limitOf(PlanCounter.REFERRAL)).isZero();
        assertThat(plan.limitOf(PlanCounter.RULES)).isNull();
        assertThat(plan.isMissing(PlanCounter.RULES)).isFalse();
        assertThat(plan.isMissing(PlanCounter.PROMOS)).isTrue();
        assertThat(calls).hasValue(1);
    }

    @Test
    void neverAppliesThePlanOfAnotherOrganization() {
        assertThat(answering(200, context(UUID.randomUUID())).currentPlan(TENANT).block().isKnown()).isFalse();
    }

    @Test
    void limitsNothingWithoutPlanOrWhenTheKernelIsDown() {
        assertThat(answering(200, "{\"success\":true,\"data\":{\"organizationId\":\"" + TENANT.value() + "\"}}")
                .currentPlan(TENANT).block().isKnown()).isFalse();
        server.disposeNow();
        assertThat(answering(503, "{}").currentPlan(TENANT).block().isKnown()).isFalse();
    }
}
