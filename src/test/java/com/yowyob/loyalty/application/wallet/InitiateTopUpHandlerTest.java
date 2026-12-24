package com.yowyob.loyalty.application.wallet;

import com.yowyob.loyalty.application.wallet.handler.InitiateTopUpHandler;
import com.yowyob.loyalty.domain.shared.model.TenantId;
import com.yowyob.loyalty.domain.shared.model.UserId;
import com.yowyob.loyalty.domain.wallet.exception.WalletDomainException;
import com.yowyob.loyalty.domain.wallet.model.PaymentOrder;
import com.yowyob.loyalty.domain.wallet.model.PaymentOrderRequest;
import com.yowyob.loyalty.domain.wallet.model.PaymentRequest;
import com.yowyob.loyalty.domain.wallet.model.PaymentStatus;
import com.yowyob.loyalty.domain.wallet.model.Wallet;
import com.yowyob.loyalty.domain.wallet.model.WalletPolicy;
import com.yowyob.loyalty.domain.wallet.port.out.IdempotencyPort;
import com.yowyob.loyalty.domain.wallet.port.out.PaymentGatewayPort;
import com.yowyob.loyalty.domain.wallet.port.out.PaymentRequestRepository;
import com.yowyob.loyalty.domain.wallet.port.out.WalletPolicyRepository;
import com.yowyob.loyalty.domain.wallet.port.out.WalletRepository;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class InitiateTopUpHandlerTest {

    private static final TenantId TENANT = TenantId.of(UUID.randomUUID());
    private static final UserId MEMBER = UserId.of(UUID.randomUUID());

    private final WalletRepository wallets = mock();
    private final WalletPolicyRepository policies = mock();
    private final PaymentRequestRepository requests = mock();
    private final PaymentGatewayPort gateway = mock();
    private final IdempotencyPort idempotency = mock();

    private InitiateTopUpHandler handlerFor(String walletCurrency) {
        when(idempotency.registerIfAbsent(any(), any(), any(), any())).thenReturn(Mono.just(true));
        when(policies.findByTenant(TENANT)).thenReturn(Mono.just(WalletPolicy.defaults()));
        when(wallets.findByMemberAndTenant(MEMBER, TENANT)).thenReturn(Mono.just(
                Wallet.create(UUID.randomUUID(), TENANT, MEMBER, walletCurrency, true)));
        when(requests.save(any())).thenAnswer(call -> Mono.just(call.getArgument(0)));
        return new InitiateTopUpHandler(wallets, policies, requests, gateway, idempotency);
    }

    @Test
    void keepsWhatIsNeededToVerifyThePaymentLater() {
        Instant expiry = Instant.now().plusSeconds(1800);
        when(gateway.initiate(any())).thenAnswer(call -> {
            PaymentOrderRequest sent = call.getArgument(0);
            return Mono.just(new PaymentOrder("session-1", "OPEN", PaymentStatus.PENDING, sent.reference(),
                    TENANT.value(), "https://kernel/pay/1", sent.amount(), sent.currency(), expiry));
        });

        StepVerifier.create(handlerFor("XAF").initiateTopUp(TENANT, MEMBER, new BigDecimal("1500"), "k"))
                .assertNext(result -> {
                    assertThat(result.externalRef()).isEqualTo("session-1");
                    assertThat(result.redirectUrl()).isEqualTo("https://kernel/pay/1");
                    assertThat(result.expiresAt()).isEqualTo(expiry);
                }).verifyComplete();

        ArgumentCaptor<PaymentRequest> saved = ArgumentCaptor.forClass(PaymentRequest.class);
        verify(requests).save(saved.capture());
        PaymentRequest request = saved.getValue();
        assertThat(request.matches(new PaymentOrder("session-1", "PAID", PaymentStatus.COMPLETED,
                "LOYALTY-" + request.id(), TENANT.value(), null, new BigDecimal("1500.00"), "XAF", null))).isTrue();
    }

    @Test
    void refusesAWalletThatIsNotInXaf() {
        StepVerifier.create(handlerFor("EUR").initiateTopUp(TENANT, MEMBER, BigDecimal.TEN, "k"))
                .verifyError(WalletDomainException.class);
        verify(gateway, never()).initiate(any());
    }
}
