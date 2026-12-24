package com.yowyob.loyalty.infrastructure.kernelcore.adapter;

import com.yowyob.loyalty.infrastructure.kernelcore.dto.KernelApiResponse;
import com.yowyob.loyalty.infrastructure.kernelcore.dto.KernelSwitchContextRequestDto;
import com.yowyob.loyalty.infrastructure.kernelcore.dto.KernelSwitchedContextDto;
import com.yowyob.loyalty.infrastructure.kernelcore.dto.KernelWorkContextDto;
import com.yowyob.loyalty.infrastructure.kernelcore.dto.KernelWorkContextsDto;
import com.yowyob.loyalty.shared.exception.ContextNotAvailableException;
import com.yowyob.loyalty.shared.exception.KernelCoreUnavailableException;
import com.yowyob.loyalty.shared.exception.SessionExpiredException;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpHeaders;
import org.springframework.web.reactive.function.client.ClientResponse;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientRequestException;
import reactor.core.publisher.Mono;

import java.util.List;

/**
 * Organisations et agences de la personne connectée, et passage de l'une à l'autre sans mot de
 * passe. Le noyau lit le contexte dans le jeton signé : changer d'organisation, c'est obtenir de
 * nouveaux jetons, pas seulement envoyer un autre X-Organization-Id.
 */
public class KernelCoreContextAdapter {

    private static final ParameterizedTypeReference<KernelApiResponse<KernelWorkContextsDto>> CONTEXTS_TYPE =
            new ParameterizedTypeReference<>() {};
    private static final ParameterizedTypeReference<KernelApiResponse<KernelSwitchedContextDto>> SWITCHED_TYPE =
            new ParameterizedTypeReference<>() {};

    private final WebClient kernelCoreWebClient;

    public KernelCoreContextAdapter(WebClient kernelCoreWebClient) {
        this.kernelCoreWebClient = kernelCoreWebClient;
    }

    /** GET /api/auth/me/contexts, marqués selon qu'ils ouvrent cette application (X-Client-Id). */
    public Mono<List<KernelWorkContextDto>> listContexts(String accessToken) {
        return call(kernelCoreWebClient.get().uri("/api/auth/me/contexts"), accessToken, CONTEXTS_TYPE)
                .map(KernelWorkContextsDto::contexts);
    }

    /** POST /api/auth/switch-context : nouvelle session dans le contexte choisi. */
    public Mono<KernelSwitchedContextDto> switchContext(String accessToken, KernelSwitchContextRequestDto choice) {
        return call(kernelCoreWebClient.post().uri("/api/auth/switch-context").bodyValue(choice),
                accessToken, SWITCHED_TYPE);
    }

    private <T> Mono<T> call(WebClient.RequestHeadersSpec<?> request, String accessToken,
                             ParameterizedTypeReference<KernelApiResponse<T>> type) {
        return request
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                .retrieve()
                .onStatus(status -> status.isError(), KernelCoreContextAdapter::toError)
                .bodyToMono(type)
                .filter(response -> response.isSuccess() && response.getData() != null)
                .map(KernelApiResponse::getData)
                .switchIfEmpty(Mono.error(() -> new KernelCoreUnavailableException(
                        "Réponse KernelCore invalide pour le choix de l'organisation")))
                .onErrorMap(WebClientRequestException.class, ex -> new KernelCoreUnavailableException(
                        "KernelCore injoignable (choix de l'organisation): " + ex.getMessage()));
    }

    private static Mono<Throwable> toError(ClientResponse response) {
        int status = response.statusCode().value();
        return response.bodyToMono(String.class).defaultIfEmpty("").map(body -> switch (status) {
            case 401 -> new SessionExpiredException("Session expirée, reconnectez-vous");
            case 403 -> new ContextNotAvailableException(KernelCoreAuthAdapter.explain(body));
            default -> new KernelCoreUnavailableException(
                    "KernelCore n'a pas pu traiter le choix de l'organisation (HTTP " + status + ")");
        });
    }
}
