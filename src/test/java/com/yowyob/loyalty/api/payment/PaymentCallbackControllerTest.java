package com.yowyob.loyalty.api.payment;

import com.yowyob.loyalty.domain.wallet.port.in.ConfirmTopUpUseCase;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.reactive.server.WebTestClient;
import reactor.core.publisher.Mono;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class PaymentCallbackControllerTest {

    private final ConfirmTopUpUseCase confirm = mock();
    private final WebTestClient client = WebTestClient.bindToController(new PaymentCallbackController(confirm)).build();

    private WebTestClient.ResponseSpec post(String json) {
        return client.post().uri("/api/v1/payments/callbacks/kernel-core")
                .contentType(MediaType.APPLICATION_JSON).bodyValue(json).exchange();
    }

    /** La notification porte aussi « reference » : c'est bien la session qui doit être relue. */
    @Test
    void rereadsTheSessionNamedByTheNotification() {
        when(confirm.confirm("s-1")).thenReturn(Mono.empty());
        post("""
                {"event":"checkout.session.paid","sessionId":"s-1","status":"PAID",
                 "reference":"LOYALTY-1","occurredAt":"2026-12-24T12:00:00Z"}
                """).expectStatus().isAccepted();
        verify(confirm).confirm("s-1");
    }

    @Test
    void refusesANotificationWithoutSession() {
        post("{\"reference\":\"LOYALTY-1\"}").expectStatus().isBadRequest();
        verify(confirm, never()).confirm(any());
    }
}
