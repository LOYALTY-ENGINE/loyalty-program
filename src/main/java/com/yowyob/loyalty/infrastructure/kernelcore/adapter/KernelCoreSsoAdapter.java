package com.yowyob.loyalty.infrastructure.kernelcore.adapter;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.yowyob.loyalty.infrastructure.kernelcore.dto.KernelOAuthTokenResponseDto;
import com.yowyob.loyalty.shared.exception.KernelCoreUnavailableException;
import com.yowyob.loyalty.shared.exception.SsoLoginFailedException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.reactive.function.BodyInserters;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientRequestException;
import reactor.core.publisher.Mono;

/**
 * Échange du code d'autorisation SSO contre les jetons du noyau : POST /oauth2/token,
 * serveur à serveur (docs/SSO-CONTRAT.md, RFC 6749 §4.1.3).
 *
 * Le client s'authentifie en {@code client_secret_post} (identifiant et clé dans le corps) :
 * le noyau ne décode pas l'encodage URL d'un en-tête Basic, une clé contenant « + », « / »
 * ou « = » y échouerait.
 */
public class KernelCoreSsoAdapter {

    private static final Logger log = LoggerFactory.getLogger(KernelCoreSsoAdapter.class);
    private static final ObjectMapper ERROR_MAPPER = new ObjectMapper();

    private final WebClient kernelCoreWebClient;
    private final String clientId;
    private final String clientSecret;

    public KernelCoreSsoAdapter(WebClient kernelCoreWebClient, String clientId, String clientSecret) {
        this.kernelCoreWebClient = kernelCoreWebClient;
        this.clientId = clientId;
        this.clientSecret = clientSecret;
    }

    public Mono<KernelOAuthTokenResponseDto> exchangeCode(String code, String redirectUri, String codeVerifier) {
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("grant_type", "authorization_code");
        form.add("client_id", clientId);
        form.add("client_secret", clientSecret);
        form.add("code", code);
        form.add("redirect_uri", redirectUri);
        form.add("code_verifier", codeVerifier);

        return kernelCoreWebClient.post()
                .uri("/oauth2/token")
                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .accept(MediaType.APPLICATION_JSON)
                .body(BodyInserters.fromFormData(form))
                .retrieve()
                .onStatus(HttpStatusCode::is4xxClientError,
                        resp -> resp.bodyToMono(String.class).defaultIfEmpty("")
                                .flatMap(body -> Mono.error(refused(resp.statusCode().value(), body))))
                .onStatus(HttpStatusCode::is5xxServerError,
                        resp -> Mono.error(new KernelCoreUnavailableException(
                                "KernelCore indisponible pour finaliser la connexion SSO")))
                .bodyToMono(KernelOAuthTokenResponseDto.class)
                .flatMap(tokens -> tokens.accessToken() == null || tokens.accessToken().isBlank()
                        ? Mono.error(new KernelCoreUnavailableException("Réponse KernelCore invalide pour /oauth2/token"))
                        : Mono.just(tokens))
                .onErrorMap(WebClientRequestException.class, ex -> new KernelCoreUnavailableException(
                        "KernelCore injoignable (connexion SSO): " + ex.getMessage()));
    }

    /**
     * RFC 6749 §5.2 : {@code invalid_client} (401) trahit une mauvaise clé de déploiement,
     * {@code invalid_grant} un code expiré, déjà utilisé ou une preuve PKCE fausse. Le
     * détail technique reste dans les logs ; l'utilisateur n'a qu'une chose à faire :
     * recommencer.
     */
    private static SsoLoginFailedException refused(int status, String body) {
        String error = oauthError(body);
        if ("invalid_client".equals(error)) {
            log.error("Échange SSO refusé (invalid_client) : KERNEL_SERVICE_CLIENT_ID / KERNEL_SERVICE_CLIENT_SECRET "
                    + "ne correspondent pas à une application cliente du noyau");
        } else {
            log.warn("Échange SSO refusé par KernelCore ({}): {}", status, error != null ? error : body);
        }
        return new SsoLoginFailedException("La connexion n'a pas pu être finalisée : recommencez. ("
                + (error != null ? error : "HTTP " + status) + ")");
    }

    static String oauthError(String body) {
        if (body == null || body.isBlank()) {
            return null;
        }
        try {
            JsonNode node = ERROR_MAPPER.readTree(body);
            JsonNode error = node.get("error");
            return error != null && error.isTextual() ? error.asText() : null;
        } catch (Exception e) {
            return null;
        }
    }
}
