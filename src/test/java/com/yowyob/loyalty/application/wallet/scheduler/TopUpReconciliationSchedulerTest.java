package com.yowyob.loyalty.application.wallet.scheduler;

import com.yowyob.loyalty.domain.wallet.model.PaymentRequest;
import com.yowyob.loyalty.domain.wallet.model.PaymentStatus;
import com.yowyob.loyalty.domain.wallet.port.in.ConfirmTopUpUseCase;
import com.yowyob.loyalty.domain.wallet.port.out.PaymentRequestRepository;
import org.junit.jupiter.api.Test;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class TopUpReconciliationSchedulerTest {

    private static PaymentRequest request(String ref) {
        return new PaymentRequest(null, null, null, null, null, ref, null, null, null, null, null, null,
                null, null, null, PaymentStatus.PENDING, null, null, null, null);
    }

    @Test
    void oneFailureDoesNotStopTheOthers() {
        PaymentRequestRepository repository = mock();
        ConfirmTopUpUseCase confirm = mock();
        when(repository.findUnsettledTopUps(any(), any())).thenReturn(Flux.just(request("a"), request("b")));
        when(confirm.confirm("a")).thenReturn(Mono.error(new IllegalStateException("panne")));
        when(confirm.confirm("b")).thenReturn(Mono.just(request("b")));

        StepVerifier.create(new TopUpReconciliationScheduler(repository, confirm).reconcile()).verifyComplete();
        verify(confirm).confirm("b");
    }
}
