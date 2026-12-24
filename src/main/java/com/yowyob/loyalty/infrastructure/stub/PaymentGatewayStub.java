package com.yowyob.loyalty.infrastructure.stub;

import com.yowyob.loyalty.domain.shared.model.TenantId;
import com.yowyob.loyalty.domain.wallet.model.PaymentOrder;
import com.yowyob.loyalty.domain.wallet.model.PaymentOrderRequest;
import com.yowyob.loyalty.domain.wallet.model.PaymentStatus;
import com.yowyob.loyalty.domain.wallet.port.out.PaymentGatewayPort;
import com.yowyob.loyalty.shared.exception.PaymentGatewayException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Passerelle de paiement active tant que {@code app.kernel-core.payments.enabled} est faux.
 *
 * <p>En dev et en test, elle simule un paiement accepté dès la première relecture, sans page de
 * paiement. Ailleurs, elle refuse la recharge : la simuler créditerait le wallet sans encaissement.
 */
@Component
@ConditionalOnProperty(prefix = "app.kernel-core.payments", name = "enabled",
        havingValue = "false", matchIfMissing = true)
public class PaymentGatewayStub implements PaymentGatewayPort {

    private static final Logger log = LoggerFactory.getLogger(PaymentGatewayStub.class);

    private final Map<String, PaymentOrder> paidOnNextRead = new ConcurrentHashMap<>();
    private final boolean simulate;

    public PaymentGatewayStub(Environment environment) {
        this.simulate = environment.acceptsProfiles(Profiles.of("dev", "test"));
        log.warn(simulate
                ? "Recharges de wallet SIMULÉES : aucun encaissement (KERNEL_PAYMENTS_ENABLED=false)."
                : "Recharges de wallet refusées : paiement non activé (KERNEL_PAYMENTS_ENABLED=false).");
    }

    @Override
    public Mono<PaymentOrder> initiate(PaymentOrderRequest request) {
        if (!simulate) {
            return Mono.error(new PaymentGatewayException("La recharge en ligne n'est pas encore activée"));
        }
        String id = UUID.randomUUID().toString();
        paidOnNextRead.put(id, order(id, "PAID", PaymentStatus.COMPLETED, request));
        return Mono.just(order(id, "OPEN", PaymentStatus.PENDING, request));
    }

    @Override
    public Mono<PaymentOrder> fetch(TenantId tenantId, String orderId) {
        return Mono.justOrEmpty(paidOnNextRead.get(orderId));
    }

    private static PaymentOrder order(String id, String rawStatus, PaymentStatus status, PaymentOrderRequest request) {
        return new PaymentOrder(id, rawStatus, status, request.reference(), request.tenantId().value(), null,
                request.amount(), request.currency(), Instant.now().plus(Duration.ofMinutes(30)));
    }
}
