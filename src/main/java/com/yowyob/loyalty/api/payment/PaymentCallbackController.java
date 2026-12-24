package com.yowyob.loyalty.api.payment;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.yowyob.loyalty.domain.wallet.port.in.ConfirmTopUpUseCase;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Mono;

/**
 * Notifications de la caisse Yowyob ({@code webhookUrl} d'une session de paiement).
 *
 * <p>Elles ne sont pas signées : la route est donc publique et rien de ce qu'elle reçoit n'est
 * cru. On n'en retient que l'identifiant de session, puis {@link ConfirmTopUpUseCase} relit le
 * paiement auprès de Kernel Core. Une notification forgée ne peut que provoquer cette relecture.
 */
@RestController
@RequestMapping("/api/v1/payments/callbacks")
@Tag(name = "Paiements", description = "Notifications de la passerelle de paiement")
public class PaymentCallbackController {

    private final ConfirmTopUpUseCase confirmTopUpUseCase;

    public PaymentCallbackController(@Qualifier("confirmTopUpHandler") ConfirmTopUpUseCase confirmTopUpUseCase) {
        this.confirmTopUpUseCase = confirmTopUpUseCase;
    }

    @PostMapping("/kernel-core")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public Mono<Void> onCheckoutEvent(@Valid @RequestBody CheckoutEvent event) {
        return confirmTopUpUseCase.confirm(event.sessionId()).then();
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record CheckoutEvent(@NotBlank String sessionId) {}
}
