package com.yowyob.loyalty.application.wallet.scheduler;

import com.yowyob.loyalty.domain.wallet.port.in.ConfirmTopUpUseCase;
import com.yowyob.loyalty.domain.wallet.port.out.PaymentRequestRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

import java.time.Duration;
import java.time.Instant;

/**
 * Rattrape les recharges payées dont ni la notification (trois tentatives seulement) ni le
 * retour du payeur ne nous sont parvenus. Sans risque de double crédit : voir ConfirmTopUpHandler.
 */
@Component
public class TopUpReconciliationScheduler {

    private static final Logger log = LoggerFactory.getLogger(TopUpReconciliationScheduler.class);

    /** Au-delà, un paiement resté illisible demande un traitement manuel. */
    private static final Duration LOOKBACK = Duration.ofDays(7);

    private final PaymentRequestRepository paymentRequestRepo;
    private final ConfirmTopUpUseCase confirmTopUp;

    public TopUpReconciliationScheduler(PaymentRequestRepository paymentRequestRepo,
                                        @Qualifier("confirmTopUpHandler") ConfirmTopUpUseCase confirmTopUp) {
        this.paymentRequestRepo = paymentRequestRepo;
        this.confirmTopUp = confirmTopUp;
    }

    @Scheduled(cron = "${loyalty.topup.reconciliation.cron:0 */10 * * * *}")
    public void run() {
        reconcile().subscribe(null, e -> log.error("Réconciliation des recharges interrompue : {}", e.getMessage()));
    }

    Mono<Void> reconcile() {
        Instant now = Instant.now();
        return paymentRequestRepo.findUnsettledTopUps(now.minus(LOOKBACK), now)
                .concatMap(request -> confirmTopUp.confirm(request.externalRef())
                        .doOnNext(r -> log.info("Recharge {} réconciliée : {}", r.externalRef(), r.status()))
                        .onErrorResume(e -> {
                            log.warn("Recharge {} non réconciliée : {}", request.externalRef(), e.getMessage());
                            return Mono.empty();
                        }))
                .then();
    }
}
