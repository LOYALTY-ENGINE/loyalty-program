package com.yowyob.loyalty.infrastructure.kernelcore.adapter;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.yowyob.loyalty.domain.shared.model.TenantId;
import com.yowyob.loyalty.domain.shared.model.UserId;
import com.yowyob.loyalty.domain.wallet.model.PaymentOrderRequest;
import com.yowyob.loyalty.domain.wallet.model.PaymentStatus;
import com.yowyob.loyalty.infrastructure.kernelcore.config.KernelCoreProperties;
import com.yowyob.loyalty.shared.exception.KernelCoreUnavailableException;
import com.yowyob.loyalty.shared.exception.PaymentGatewayException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;
import reactor.netty.DisposableServer;
import reactor.netty.http.server.HttpServer;
import reactor.netty.http.server.HttpServerRequest;
import reactor.netty.http.server.HttpServerResponse;
import reactor.test.StepVerifier;

import java.math.BigDecimal;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;

/** Contrat « Caisse Yowyob » : ouverture et relecture d'une session de paiement. */
class KernelCorePaymentGatewayAdapterTest {

    private static final TenantId MERCHANT = TenantId.of(UUID.randomUUID());
    private static final UserId MEMBER = UserId.of(UUID.randomUUID());
    private static final PaymentOrderRequest REQUEST = new PaymentOrderRequest(
            MERCHANT, MEMBER, new BigDecimal("1500"), "XAF", "Recharge", "LOYALTY-1");

    private final AtomicReference<String> tenant = new AtomicReference<>();
    private final AtomicReference<String> body = new AtomicReference<>();
    private final KernelCoreProperties properties = new KernelCoreProperties();
    private DisposableServer server;

    @AfterEach
    void stop() {
        if (server != null) server.disposeNow();
    }

    private KernelCorePaymentGatewayAdapter against(int status, String json) {
        server = HttpServer.create().port(0).route(routes -> routes
                .post("/api/payments/checkout-sessions", (req, res) -> answer(req, res, status, json))
                .get("/api/payments/checkout-sessions/s-1", (req, res) -> answer(req, res, status, json))).bindNow();
        properties.setTenantId("tenant-yowyob");
        return new KernelCorePaymentGatewayAdapter(
                WebClient.create("http://localhost:" + server.port()), properties);
    }

    private Mono<Void> answer(HttpServerRequest req, HttpServerResponse res, int status, String json) {
        tenant.set(req.requestHeaders().get("X-Tenant-Id"));
        return req.receive().aggregate().asString().doOnNext(body::set)
                .then(res.status(status).header("Content-Type", "application/json")
                        .sendString(Mono.just(json)).then());
    }

    private static final String CREATED = """
            {"success":true,"data":{"session":{"id":"s-1","status":"OPEN","amount":1500,"currency":"XAF",
             "expiresAt":"2026-12-24T12:30:00Z"},"checkoutUrl":"https://kernel/pay/checkout/s-1"}}
            """;

    @Test
    void opensASessionForTheMerchantOrganization() throws Exception {
        properties.getPayments().setReturnUrl("https://app.test/portal/members/{memberId}");
        properties.getPayments().setCallbackUrl("https://api.test/callback");

        StepVerifier.create(against(201, CREATED).initiate(REQUEST)).assertNext(order -> {
            assertThat(order.id()).isEqualTo("s-1");
            assertThat(order.status()).isEqualTo(PaymentStatus.PENDING);
            assertThat(order.redirectUrl()).isEqualTo("https://kernel/pay/checkout/s-1");
            assertThat(order.expiresAt()).isNotNull();
        }).verifyComplete();

        JsonNode sent = new ObjectMapper().readTree(body.get());
        assertThat(tenant.get()).isEqualTo("tenant-yowyob");
        assertThat(sent.path("merchantOrganizationId").asText()).isEqualTo(MERCHANT.value().toString());
        assertThat(sent.path("items").path(0).path("quantity").asInt()).isEqualTo(1);
        assertThat(sent.path("items").path(0).path("unitAmount").decimalValue()).isEqualByComparingTo("1500");
        assertThat(sent.path("reference").asText()).isEqualTo("LOYALTY-1");
        assertThat(sent.path("returnUrl").asText()).isEqualTo("https://app.test/portal/members/" + MEMBER.value());
        assertThat(sent.path("webhookUrl").asText()).isEqualTo("https://api.test/callback");
    }

    @Test
    void leavesOutTheAddressesThatAreNotConfigured() throws Exception {
        properties.getPayments().setReturnUrl("");
        StepVerifier.create(against(201, CREATED).initiate(REQUEST)).expectNextCount(1).verifyComplete();

        JsonNode sent = new ObjectMapper().readTree(body.get());
        assertThat(sent.has("returnUrl")).isFalse();
        assertThat(sent.has("webhookUrl")).isFalse();
    }

    @Test
    void readsBackEverythingNeededForTheVerification() {
        String json = """
                {"success":true,"data":{"id":"s-1","status":"PAID","amount":1500.00,"currency":"XAF",
                 "reference":"LOYALTY-1","merchantOrganizationId":"%s","inconnu":1}}
                """.formatted(MERCHANT.value());

        StepVerifier.create(against(200, json).fetch(MERCHANT, "s-1")).assertNext(order -> {
            assertThat(order.status()).isEqualTo(PaymentStatus.COMPLETED);
            assertThat(order.amount()).isEqualByComparingTo("1500");
            assertThat(order.reference()).isEqualTo("LOYALTY-1");
            assertThat(order.merchantOrganizationId()).isEqualTo(MERCHANT.value());
        }).verifyComplete();
    }

    @Test
    void tellsARefusalFromAnOutage() {
        StepVerifier.create(against(400, "{\"errorCode\":\"CHECKOUT_INVALID\"}").initiate(REQUEST))
                .verifyError(PaymentGatewayException.class);
        server.disposeNow();
        StepVerifier.create(against(503, "{}").fetch(MERCHANT, "s-1"))
                .verifyError(KernelCoreUnavailableException.class);
    }
}
