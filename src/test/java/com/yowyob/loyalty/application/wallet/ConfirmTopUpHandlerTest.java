package com.yowyob.loyalty.application.wallet;

import com.yowyob.loyalty.application.wallet.handler.ConfirmTopUpHandler;
import com.yowyob.loyalty.domain.shared.model.TenantId;
import com.yowyob.loyalty.domain.shared.model.UserId;
import com.yowyob.loyalty.domain.wallet.exception.WalletDomainException;
import com.yowyob.loyalty.domain.wallet.model.PaymentDirection;
import com.yowyob.loyalty.domain.wallet.model.PaymentOrder;
import com.yowyob.loyalty.domain.wallet.model.PaymentRequest;
import com.yowyob.loyalty.domain.wallet.model.PaymentStatus;
import com.yowyob.loyalty.domain.wallet.model.TransactionSource;
import com.yowyob.loyalty.domain.wallet.model.WalletCreditResult;
import com.yowyob.loyalty.domain.wallet.model.WalletTransaction;
import com.yowyob.loyalty.domain.wallet.port.in.CreditWalletUseCase;
import com.yowyob.loyalty.domain.wallet.port.out.PaymentGatewayPort;
import com.yowyob.loyalty.domain.wallet.port.out.PaymentRequestRepository;
import com.yowyob.loyalty.domain.wallet.port.out.WalletTransactionRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.reactive.TransactionalOperator;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Le crédit ne dépend que de ce que la passerelle répond et de ce que le grand livre contient. */
class ConfirmTopUpHandlerTest {

    private static final String SESSION = "session-123";
    private static final String REFERENCE = "LOYALTY-1";
    private static final String KEY = "topup-" + SESSION;
    private static final TenantId TENANT = TenantId.of(UUID.randomUUID());
    private static final UserId MEMBER = UserId.of(UUID.randomUUID());
    private static final BigDecimal AMOUNT = new BigDecimal("5000");

    private final PaymentRequestRepository repository = mock();
    private final PaymentGatewayPort gateway = mock();
    private final CreditWalletUseCase credit = mock();
    private final WalletTransactionRepository ledger = mock();
    private final TransactionalOperator transaction = mock();
    private final ConfirmTopUpHandler handler =
            new ConfirmTopUpHandler(repository, gateway, credit, ledger, transaction);

    @BeforeEach
    void setUp() {
        when(repository.findByExternalRef(any())).thenReturn(Mono.empty());
        when(repository.findByExternalRef(SESSION)).thenReturn(Mono.just(request(PaymentStatus.PENDING)));
        when(repository.update(any())).thenAnswer(call -> Mono.just(call.getArgument(0)));
        when(ledger.findByIdempotencyKey(KEY)).thenReturn(Mono.empty());
        when(transaction.transactional(any(Mono.class))).thenAnswer(call -> call.getArgument(0));
        creditAnswers(Mono.just(new WalletCreditResult(null, AMOUNT, AMOUNT)));
    }

    @Test
    void creditsTheWalletWhenThePaymentIsConfirmed() {
        gatewayAnswers(paid(AMOUNT, "XAF", REFERENCE, TENANT.value()));

        StepVerifier.create(handler.confirm(SESSION)).assertNext(request -> {
            assertThat(request.status()).isEqualTo(PaymentStatus.COMPLETED);
            assertThat(request.confirmedAt()).isNotNull();
        }).verifyComplete();

        verify(credit).credit(TENANT, MEMBER, AMOUNT, TransactionSource.TOPUP_GATEWAY, SESSION, KEY);
    }

    @Test
    void refusesAPaymentThatIsNotTheOneRequested() {
        PaymentOrder[] mismatches = {
                paid(new BigDecimal("50"), "XAF", REFERENCE, TENANT.value()),
                paid(AMOUNT, "EUR", REFERENCE, TENANT.value()),
                paid(AMOUNT, "XAF", "LOYALTY-2", TENANT.value()),
                paid(AMOUNT, "XAF", REFERENCE, UUID.randomUUID()),
                paid(null, null, null, null)
        };
        for (PaymentOrder order : mismatches) {
            gatewayAnswers(order);
            StepVerifier.create(handler.confirm(SESSION)).verifyError(WalletDomainException.class);
        }
        verifyNoCredit();
        verify(repository, never()).update(any());
    }

    @Test
    void doesNotCreditWhileThePaymentIsOpen() {
        gatewayAnswers(order("OPEN", PaymentStatus.PENDING, AMOUNT, "XAF", REFERENCE, TENANT.value()));

        StepVerifier.create(handler.confirm(SESSION))
                .assertNext(request -> assertThat(request.status()).isEqualTo(PaymentStatus.PENDING))
                .verifyComplete();
        verifyNoCredit();
    }

    @Test
    void doesNothingOnceTheTopUpIsFinal() {
        when(repository.findByExternalRef(SESSION)).thenReturn(Mono.just(request(PaymentStatus.COMPLETED)));

        StepVerifier.create(handler.confirm(SESSION)).expectNextCount(1).verifyComplete();
        verify(gateway, never()).fetch(any(), any());
        verifyNoCredit();
    }

    @Test
    void onlyUpdatesTheTraceWhenTheLedgerAlreadyHoldsTheCredit() {
        gatewayAnswers(paid(AMOUNT, "XAF", REFERENCE, TENANT.value()));
        when(ledger.findByIdempotencyKey(KEY)).thenReturn(Mono.just(mock(WalletTransaction.class)));

        StepVerifier.create(handler.confirm(SESSION))
                .assertNext(request -> assertThat(request.status()).isEqualTo(PaymentStatus.COMPLETED))
                .verifyComplete();
        verifyNoCredit();
    }

    @Test
    void acceptsAConcurrentConfirmationThatCreditedFirst() {
        gatewayAnswers(paid(AMOUNT, "XAF", REFERENCE, TENANT.value()));
        creditAnswers(Mono.error(new IllegalStateException("conflit de version")));
        when(ledger.findByIdempotencyKey(KEY))
                .thenReturn(Mono.empty(), Mono.just(mock(WalletTransaction.class)));

        StepVerifier.create(handler.confirm(SESSION))
                .assertNext(request -> assertThat(request.status()).isEqualTo(PaymentStatus.COMPLETED))
                .verifyComplete();
    }

    /** Régression : un crédit échoué était pris pour un crédit fait à la confirmation suivante. */
    @Test
    void aFailedCreditLeavesTheTopUpOpenAndIsRetried() {
        gatewayAnswers(paid(AMOUNT, "XAF", REFERENCE, TENANT.value()));
        creditAnswers(Mono.error(new WalletDomainException("Wallet gelé")));
        StepVerifier.create(handler.confirm(SESSION)).verifyErrorMessage("Wallet gelé");
        verify(repository, never()).update(any());

        creditAnswers(Mono.just(new WalletCreditResult(null, AMOUNT, AMOUNT)));
        StepVerifier.create(handler.confirm(SESSION)).expectNextCount(1).verifyComplete();
        verify(credit, times(2)).credit(any(), any(), any(), any(), any(), any());
    }

    @Test
    void doesNotReportSuccessWhenTheWalletIsMissing() {
        gatewayAnswers(paid(AMOUNT, "XAF", REFERENCE, TENANT.value()));
        creditAnswers(Mono.empty());

        StepVerifier.create(handler.confirm(SESSION)).verifyError(WalletDomainException.class);
        verify(repository, never()).update(any());
    }

    @Test
    void rejectsAnUnknownReference() {
        StepVerifier.create(handler.confirm("inconnue")).verifyError(WalletDomainException.class);
    }

    private void gatewayAnswers(PaymentOrder order) {
        when(gateway.fetch(TENANT, SESSION)).thenReturn(Mono.just(order));
    }

    private void creditAnswers(Mono<WalletCreditResult> answer) {
        when(credit.credit(any(), any(), any(), any(), any(), any())).thenReturn(answer);
    }

    private void verifyNoCredit() {
        verify(credit, never()).credit(any(), any(), any(), any(), any(), any());
    }

    private static PaymentOrder paid(BigDecimal amount, String currency, String reference, UUID merchant) {
        return order("PAID", PaymentStatus.COMPLETED, amount, currency, reference, merchant);
    }

    private static PaymentOrder order(String raw, PaymentStatus status, BigDecimal amount, String currency,
                                      String reference, UUID merchant) {
        return new PaymentOrder(SESSION, raw, status, reference, merchant, null, amount, currency, Instant.now());
    }

    private static PaymentRequest request(PaymentStatus status) {
        Instant now = Instant.now();
        return new PaymentRequest(UUID.randomUUID(), TENANT, UUID.randomUUID(), MEMBER, null, SESSION,
                "YOWYOB_PAY", "YOWYOB_WALLET", PaymentDirection.INBOUND, AMOUNT, "XAF", null, REFERENCE,
                "https://kernel/pay", "idem-1", status, "OPEN", now, null, now.plusSeconds(1800));
    }
}
