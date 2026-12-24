package com.yowyob.loyalty.infrastructure.stub;

import com.yowyob.loyalty.domain.shared.model.TenantId;
import com.yowyob.loyalty.domain.shared.model.UserId;
import com.yowyob.loyalty.domain.wallet.model.PaymentOrderRequest;
import com.yowyob.loyalty.domain.wallet.model.PaymentStatus;
import com.yowyob.loyalty.shared.exception.PaymentGatewayException;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;
import reactor.test.StepVerifier;

import java.math.BigDecimal;
import java.util.UUID;

class PaymentGatewayStubTest {

    private static final TenantId TENANT = TenantId.of(UUID.randomUUID());
    private static final PaymentOrderRequest REQUEST = new PaymentOrderRequest(
            TENANT, UserId.of(UUID.randomUUID()), BigDecimal.TEN, "XAF", "Recharge", "LOYALTY-1");

    private static PaymentGatewayStub stub(String... profiles) {
        MockEnvironment environment = new MockEnvironment();
        environment.setActiveProfiles(profiles);
        return new PaymentGatewayStub(environment);
    }

    @Test
    void simulatesAPaymentInDevelopment() {
        PaymentGatewayStub stub = stub("dev");
        StepVerifier.create(stub.initiate(REQUEST).flatMap(order -> stub.fetch(TENANT, order.id())))
                .expectNextMatches(order -> order.status() == PaymentStatus.COMPLETED).verifyComplete();
    }

    /** Render active « stub » en production : simuler y donnerait de l'argent sans encaissement. */
    @Test
    void refusesTopUpsOutsideDevelopment() {
        StepVerifier.create(stub("no-kafka", "stub").initiate(REQUEST)).verifyError(PaymentGatewayException.class);
        StepVerifier.create(stub().initiate(REQUEST)).verifyError(PaymentGatewayException.class);
    }
}
