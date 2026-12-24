package com.yowyob.loyalty.application.wallet.handler;

import com.yowyob.loyalty.domain.wallet.exception.WalletDomainException;
import com.yowyob.loyalty.domain.wallet.model.PaymentDirection;
import com.yowyob.loyalty.domain.wallet.model.PaymentOrder;
import com.yowyob.loyalty.domain.wallet.model.PaymentRequest;
import com.yowyob.loyalty.domain.wallet.model.TransactionSource;
import com.yowyob.loyalty.domain.wallet.port.in.ConfirmTopUpUseCase;
import com.yowyob.loyalty.domain.wallet.port.in.CreditWalletUseCase;
import com.yowyob.loyalty.domain.wallet.port.out.PaymentGatewayPort;
import com.yowyob.loyalty.domain.wallet.port.out.PaymentRequestRepository;
import com.yowyob.loyalty.domain.wallet.port.out.WalletTransactionRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;
import org.springframework.transaction.reactive.TransactionalOperator;
import reactor.core.publisher.Mono;

import java.time.Instant;

/**
 * Réconcilie une recharge avec la passerelle, puis crédite le wallet si l'encaissement est
 * confirmé.
 *
 * <p>Le contenu d'une notification entrante n'est jamais cru sur parole : on relit le paiement
 * et on vérifie montant, devise, référence et bénéficiaire avant de créditer.
 *
 * <p>Le grand livre fait foi contre le double crédit : la transaction {@code topup-<id>} y est
 * unique, et elle est écrite avec le nouveau solde ou pas du tout. Une clé Redis ne conviendrait
 * pas : posée avant le crédit, elle ferait passer un crédit échoué pour un crédit fait, et le
 * payeur perdrait son argent.
 */
@Service
public class ConfirmTopUpHandler implements ConfirmTopUpUseCase {

    private static final Logger log = LoggerFactory.getLogger(ConfirmTopUpHandler.class);

    private final PaymentRequestRepository paymentRequestRepo;
    private final PaymentGatewayPort paymentGateway;
    private final CreditWalletUseCase creditWalletUseCase;
    private final WalletTransactionRepository ledger;
    private final TransactionalOperator transaction;

    public ConfirmTopUpHandler(PaymentRequestRepository paymentRequestRepo,
                               PaymentGatewayPort paymentGateway,
                               @Qualifier("walletDomainService") CreditWalletUseCase creditWalletUseCase,
                               WalletTransactionRepository ledger,
                               TransactionalOperator transaction) {
        this.paymentRequestRepo = paymentRequestRepo;
        this.paymentGateway = paymentGateway;
        this.creditWalletUseCase = creditWalletUseCase;
        this.ledger = ledger;
        this.transaction = transaction;
    }

    @Override
    public Mono<PaymentRequest> confirm(String externalRef) {
        return paymentRequestRepo.findByExternalRef(externalRef)
                .switchIfEmpty(Mono.error(new WalletDomainException(
                        "Aucune demande de paiement connue pour la référence " + externalRef)))
                .flatMap(request -> {
                    if (request.direction() != PaymentDirection.INBOUND) {
                        return Mono.error(new WalletDomainException(
                                "La référence " + externalRef + " n'est pas une recharge"));
                    }
                    if (request.isFinal()) {
                        return Mono.just(request);
                    }
                    return paymentGateway.fetch(request.tenantId(), externalRef)
                            .flatMap(order -> applyState(request, order));
                });
    }

    private Mono<PaymentRequest> applyState(PaymentRequest request, PaymentOrder order) {
        PaymentRequest refreshed = request.withGatewayState(order, Instant.now());
        if (!order.status().isSuccessful()) {
            return paymentRequestRepo.update(refreshed);
        }
        if (!request.matches(order)) {
            log.error("Recharge {} annoncée payée mais non conforme, crédit refusé : attendu {} {} réf {} pour {}, "
                            + "reçu {} {} réf {} pour {}",
                    request.externalRef(),
                    request.amount(), request.currency(), request.providerReference(), request.tenantId().value(),
                    order.amount(), order.currency(), order.reference(), order.merchantOrganizationId());
            return Mono.error(new WalletDomainException(
                    "Le paiement reçu ne correspond pas à la recharge demandée"));
        }
        return creditOnce(refreshed).then(Mono.defer(() -> paymentRequestRepo.update(refreshed)));
    }

    private Mono<Void> creditOnce(PaymentRequest request) {
        String key = "topup-" + request.externalRef();
        return alreadyCredited(key).flatMap(done -> done
                ? Mono.<Void>empty()
                : transaction.transactional(credit(request, key))
                        // Une confirmation concurrente a pu passer entre-temps : seul le grand
                        // livre dit si cet échec est bénin.
                        .onErrorResume(error -> alreadyCredited(key)
                                .flatMap(credited -> credited ? Mono.<Void>empty() : Mono.error(error))));
    }

    private Mono<Boolean> alreadyCredited(String key) {
        return ledger.findByIdempotencyKey(key).hasElement();
    }

    private Mono<Void> credit(PaymentRequest request, String key) {
        return creditWalletUseCase.credit(request.tenantId(), request.memberId(), request.amount(),
                        TransactionSource.TOPUP_GATEWAY, request.externalRef(), key)
                .switchIfEmpty(Mono.error(new WalletDomainException("Aucun wallet pour ce membre")))
                .then();
    }
}
