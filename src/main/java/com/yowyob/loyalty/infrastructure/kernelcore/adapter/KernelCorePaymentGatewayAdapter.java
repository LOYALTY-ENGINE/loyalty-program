package com.yowyob.loyalty.infrastructure.kernelcore.adapter;

import com.yowyob.loyalty.domain.shared.model.TenantId;
import com.yowyob.loyalty.domain.wallet.model.PaymentOrder;
import com.yowyob.loyalty.domain.wallet.model.PaymentOrderRequest;
import com.yowyob.loyalty.domain.wallet.port.out.PaymentGatewayPort;
import com.yowyob.loyalty.infrastructure.kernelcore.config.KernelCoreProperties;
import com.yowyob.loyalty.infrastructure.kernelcore.dto.KernelApiResponse;
import com.yowyob.loyalty.infrastructure.kernelcore.dto.KernelCheckoutRequest;
import com.yowyob.loyalty.infrastructure.kernelcore.dto.KernelCheckoutSession;
import com.yowyob.loyalty.shared.exception.KernelCoreUnavailableException;
import com.yowyob.loyalty.shared.exception.PaymentGatewayException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpStatusCode;
import org.springframework.web.reactive.function.client.ClientResponse;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

import java.util.List;

/**
 * Encaissement par la caisse Yowyob (/api/payments/checkout-sessions) : le payeur règle avec son
 * portefeuille Yowyob et l'argent va à l'organisation du tenant loyalty, dont l'identifiant est
 * celui de l'organisation Kernel Core.
 *
 * <p>La clé de l'application (X-Client-Id / X-Api-Key) est portée par le WebClient. Seule
 * l'application qui a ouvert une session peut la relire.
 */
public class KernelCorePaymentGatewayAdapter implements PaymentGatewayPort {

    private static final Logger log = LoggerFactory.getLogger(KernelCorePaymentGatewayAdapter.class);

    private static final String SESSIONS = "/api/payments/checkout-sessions";
    private static final String TENANT_HEADER = "X-Tenant-Id";
    private static final String MEMBER_PLACEHOLDER = "{memberId}";

    private static final ParameterizedTypeReference<KernelApiResponse<KernelCheckoutSession.Created>> CREATED_TYPE =
            new ParameterizedTypeReference<>() {};
    private static final ParameterizedTypeReference<KernelApiResponse<KernelCheckoutSession>> SESSION_TYPE =
            new ParameterizedTypeReference<>() {};

    private final WebClient kernelCoreWebClient;
    private final KernelCoreProperties properties;

    public KernelCorePaymentGatewayAdapter(WebClient kernelCoreWebClient, KernelCoreProperties properties) {
        this.kernelCoreWebClient = kernelCoreWebClient;
        this.properties = properties;
    }

    @Override
    public Mono<PaymentOrder> initiate(PaymentOrderRequest request) {
        KernelCheckoutRequest body = new KernelCheckoutRequest(
                request.tenantId().value(),
                List.of(new KernelCheckoutRequest.Item(request.description(), 1, request.amount())),
                request.currency(),
                request.reference(),
                returnUrl(request),
                blankToNull(properties.getPayments().getCallbackUrl()));

        return kernelCoreWebClient.post()
                .uri(SESSIONS)
                .header(TENANT_HEADER, properties.getTenantId())
                .bodyValue(body)
                .retrieve()
                .onStatus(HttpStatusCode::isError, response -> toGatewayError(response, "l'ouverture du paiement"))
                .bodyToMono(CREATED_TYPE)
                .flatMap(response -> unwrap(response, "ouverture du paiement"))
                .flatMap(created -> created.session() == null || created.checkoutUrl() == null
                        ? Mono.error(new PaymentGatewayException("Session de paiement incomplète renvoyée par Kernel Core"))
                        : Mono.just(toDomain(created.session(), created.checkoutUrl())))
                .doOnNext(order -> log.info("Session de paiement {} ouverte ({})", order.id(), request.reference()));
    }

    @Override
    public Mono<PaymentOrder> fetch(TenantId tenantId, String orderId) {
        return kernelCoreWebClient.get()
                .uri(SESSIONS + "/{id}", orderId)
                .header(TENANT_HEADER, properties.getTenantId())
                .retrieve()
                .onStatus(HttpStatusCode::isError, response -> toGatewayError(response, "la lecture du paiement"))
                .bodyToMono(SESSION_TYPE)
                .flatMap(response -> unwrap(response, "lecture du paiement"))
                .map(session -> toDomain(session, null));
    }

    private String returnUrl(PaymentOrderRequest request) {
        String template = blankToNull(properties.getPayments().getReturnUrl());
        return template == null ? null
                : template.replace(MEMBER_PLACEHOLDER, request.memberId().value().toString());
    }

    private static PaymentOrder toDomain(KernelCheckoutSession session, String checkoutUrl) {
        return new PaymentOrder(
                session.id(),
                session.status(),
                KernelPaymentStatusMapper.map(session.status()),
                session.reference(),
                session.merchantOrganizationId(),
                checkoutUrl,
                session.amount(),
                session.currency(),
                session.expiresAt());
    }

    private static Mono<Throwable> toGatewayError(ClientResponse response, String action) {
        HttpStatusCode status = response.statusCode();
        return response.bodyToMono(String.class).defaultIfEmpty("")
                .map(body -> status.is5xxServerError()
                        ? new KernelCoreUnavailableException("Kernel Core indisponible pour " + action + " : " + body)
                        : new PaymentGatewayException("Kernel Core a refusé " + action + " (" + status.value() + ") : " + body));
    }

    private static <T> Mono<T> unwrap(KernelApiResponse<T> response, String action) {
        return response.isSuccess() && response.getData() != null
                ? Mono.just(response.getData())
                : Mono.error(new PaymentGatewayException(
                        "Réponse Kernel Core invalide (" + action + ") : " + response.getMessage()));
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value;
    }
}
