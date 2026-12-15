package com.yowyob.loyalty.infrastructure.kernelcore.adapter;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.yowyob.loyalty.infrastructure.kernelcore.dto.KernelApiResponse;
import com.yowyob.loyalty.infrastructure.kernelcore.dto.KernelChangePasswordRequestDto;
import com.yowyob.loyalty.infrastructure.kernelcore.dto.KernelConfirmEmailVerificationRequestDto;
import com.yowyob.loyalty.infrastructure.kernelcore.dto.KernelForgotPasswordRequest;
import com.yowyob.loyalty.infrastructure.kernelcore.dto.KernelIssuedAuthChallengeDto;
import com.yowyob.loyalty.infrastructure.kernelcore.dto.KernelRefreshTokenRequestDto;
import com.yowyob.loyalty.infrastructure.kernelcore.dto.KernelRefreshTokenResponseDto;
import com.yowyob.loyalty.infrastructure.kernelcore.dto.KernelResetPasswordRequestDto;
import com.yowyob.loyalty.infrastructure.kernelcore.dto.KernelUserAccountDto;
import com.yowyob.loyalty.shared.exception.EmailVerificationFailedException;
import com.yowyob.loyalty.shared.exception.InvalidCredentialsException;
import com.yowyob.loyalty.shared.exception.KernelCoreUnavailableException;
import com.yowyob.loyalty.shared.exception.PasswordResetFailedException;
import com.yowyob.loyalty.shared.exception.SessionExpiredException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpStatusCode;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;


/**
 * Cycle de vie de la session et des credentials via KernelCore auth-core : rafraîchissement,
 * déconnexion, liens reçus par email, changement de mot de passe. La connexion elle-même
 * passe par le SSO (voir KernelCoreSsoAdapter).
 * X-Client-Id/X-Api-Key (identité du backend consommateur) sont déjà portés par défaut
 * par kernelCoreWebClient (voir KernelCoreConfig).
 */
public class KernelCoreAuthAdapter {

    private static final Logger log = LoggerFactory.getLogger(KernelCoreAuthAdapter.class);

    /** Lecture des corps d'erreur seulement : aucune configuration partagée à respecter. */
    private static final ObjectMapper ERROR_MAPPER = new ObjectMapper();

    private static final ParameterizedTypeReference<KernelApiResponse<KernelIssuedAuthChallengeDto>> CHALLENGE_TYPE =
            new ParameterizedTypeReference<>() {};

    private static final ParameterizedTypeReference<KernelApiResponse<KernelUserAccountDto>> ACCOUNT_TYPE =
            new ParameterizedTypeReference<>() {};

    private static final ParameterizedTypeReference<KernelApiResponse<KernelRefreshTokenResponseDto>> REFRESH_TYPE =
            new ParameterizedTypeReference<>() {};

    private static final ParameterizedTypeReference<KernelApiResponse<Object>> VOID_TYPE =
            new ParameterizedTypeReference<>() {};

    private final WebClient kernelCoreWebClient;

    public KernelCoreAuthAdapter(WebClient kernelCoreWebClient) {
        this.kernelCoreWebClient = kernelCoreWebClient;
    }

    /** Dernière étape : POST /api/auth/reset-password avec le jeton reçu par email. */
    public Mono<KernelUserAccountDto> resetPassword(String resetToken, String newPassword) {
        return kernelCoreWebClient.post()
                .uri("/api/auth/reset-password")
                .bodyValue(new KernelResetPasswordRequestDto(resetToken, newPassword))
                .retrieve()
                .onStatus(HttpStatusCode::is4xxClientError,
                        resp -> resp.bodyToMono(String.class).defaultIfEmpty("")
                                .flatMap(body -> Mono.error(new PasswordResetFailedException(
                                        "Réinitialisation refusée (lien expiré ou déjà utilisé): " + explain(body)))))
                .onStatus(HttpStatusCode::is5xxServerError,
                        resp -> Mono.error(new KernelCoreUnavailableException(
                                "KernelCore indisponible pour la réinitialisation de mot de passe")))
                .bodyToMono(ACCOUNT_TYPE)
                .flatMap(response -> unwrap(response, "/api/auth/reset-password",
                        PasswordResetFailedException::new))
                .doOnError(e -> log.warn("Échec réinitialisation de mot de passe KernelCore: {}", e.getMessage()));
    }

    /**
     * Changement de mot de passe par l'utilisateur connecté (Bearer obligatoire).
     * Un mot de passe courant erroné remonte en 4xx : traduit en InvalidCredentialsException
     * pour que le portail affiche « mot de passe actuel incorrect » et non une erreur générique.
     */
    public Mono<KernelUserAccountDto> changePassword(String accessToken, String currentPassword, String newPassword) {
        return kernelCoreWebClient.post()
                .uri("/api/auth/change-password")
                .header("Authorization", "Bearer " + accessToken)
                .bodyValue(new KernelChangePasswordRequestDto(currentPassword, newPassword))
                .retrieve()
                .onStatus(status -> status.value() == 400 || status.value() == 401 || status.value() == 403,
                        resp -> resp.bodyToMono(String.class).defaultIfEmpty("")
                                .flatMap(body -> Mono.error(new InvalidCredentialsException(
                                        "Changement de mot de passe refusé: " + explain(body)))))
                .onStatus(HttpStatusCode::is4xxClientError,
                        resp -> resp.bodyToMono(String.class).defaultIfEmpty("")
                                .flatMap(body -> Mono.error(new InvalidCredentialsException(
                                        "Changement de mot de passe refusé: " + explain(body)))))
                .onStatus(HttpStatusCode::is5xxServerError,
                        resp -> Mono.error(new KernelCoreUnavailableException(
                                "KernelCore indisponible pour le changement de mot de passe")))
                .bodyToMono(ACCOUNT_TYPE)
                .flatMap(response -> unwrap(response, "/api/auth/change-password",
                        InvalidCredentialsException::new))
                .doOnError(e -> log.warn("Échec changement de mot de passe KernelCore: {}", e.getMessage()));
    }

    /**
     * Renvoi de l'email de vérification, sans session : le compte tout juste inscrit ne peut
     * pas se connecter tant que l'adresse n'est pas confirmée. KernelCore répond de façon
     * neutre (« If the account exists and is unverified… ») pour ne pas révéler l'existence
     * du compte — contrat vérifié en appel réel, il n'est pas décrit dans son OpenAPI.
     */
    public Mono<KernelIssuedAuthChallengeDto> resendEmailVerification(String principal) {
        return kernelCoreWebClient.post()
                .uri("/api/auth/email-verification/resend")
                .bodyValue(new KernelForgotPasswordRequest(principal))
                .retrieve()
                .onStatus(HttpStatusCode::is4xxClientError,
                        resp -> resp.bodyToMono(String.class).defaultIfEmpty("")
                                .flatMap(body -> Mono.error(new EmailVerificationFailedException(
                                        "Renvoi de la vérification refusé: " + explain(body)))))
                .onStatus(HttpStatusCode::is5xxServerError,
                        resp -> Mono.error(new KernelCoreUnavailableException(
                                "KernelCore indisponible pour la vérification d'adresse email")))
                .bodyToMono(CHALLENGE_TYPE)
                .flatMap(response -> unwrap(response, "/api/auth/email-verification/resend",
                        EmailVerificationFailedException::new))
                .doOnError(e -> log.warn("Échec renvoi de vérification email KernelCore: {}", e.getMessage()));
    }

    /** Confirmation de l'adresse email à partir du jeton porté par le lien reçu. */
    public Mono<KernelUserAccountDto> confirmEmailVerification(String verificationToken) {
        return kernelCoreWebClient.post()
                .uri("/api/auth/email-verification/confirm")
                .bodyValue(new KernelConfirmEmailVerificationRequestDto(verificationToken))
                .retrieve()
                .onStatus(HttpStatusCode::is4xxClientError,
                        resp -> resp.bodyToMono(String.class).defaultIfEmpty("")
                                .flatMap(body -> Mono.error(new EmailVerificationFailedException(
                                        "Vérification refusée (lien expiré ou déjà utilisé): " + explain(body)))))
                .onStatus(HttpStatusCode::is5xxServerError,
                        resp -> Mono.error(new KernelCoreUnavailableException(
                                "KernelCore indisponible pour la vérification d'adresse email")))
                .bodyToMono(ACCOUNT_TYPE)
                .flatMap(response -> unwrap(response, "/api/auth/email-verification/confirm",
                        EmailVerificationFailedException::new))
                .doOnError(e -> log.warn("Échec confirmation email KernelCore: {}", e.getMessage()));
    }

    // ── Cycle de vie de la session (rafraîchissement, révocation) ─────────────────────

    /**
     * Échange un refresh token contre une nouvelle paire de jetons. KernelCore fait tourner
     * le refresh token à chaque échange : le client doit remplacer les deux, pas seulement
     * l'access token. Un refresh invalide ou expiré remonte en 401.
     */
    public Mono<KernelRefreshTokenResponseDto> refresh(String refreshToken) {
        return kernelCoreWebClient.post()
                .uri("/api/auth/refresh")
                .bodyValue(new KernelRefreshTokenRequestDto(refreshToken))
                .retrieve()
                .onStatus(HttpStatusCode::is4xxClientError,
                        resp -> Mono.error(new SessionExpiredException(
                                "Session expirée, reconnectez-vous")))
                .onStatus(HttpStatusCode::is5xxServerError,
                        resp -> Mono.error(new KernelCoreUnavailableException(
                                "KernelCore indisponible pour le rafraîchissement de session")))
                .bodyToMono(REFRESH_TYPE)
                .flatMap(response -> unwrap(response, "/api/auth/refresh", SessionExpiredException::new))
                .doOnError(e -> log.debug("Échec rafraîchissement de session KernelCore: {}", e.getMessage()));
    }

    /**
     * Révoque la session côté KernelCore. Best-effort : une déconnexion ne doit jamais
     * échouer côté portail — le client purge ses jetons quoi qu'il arrive, l'appelant
     * transforme donc l'erreur en succès silencieux.
     */
    public Mono<Void> logout(String accessToken, String refreshToken) {
        return kernelCoreWebClient.post()
                .uri("/api/auth/logout")
                .header("Authorization", "Bearer " + accessToken)
                .bodyValue(new KernelRefreshTokenRequestDto(refreshToken))
                .retrieve()
                .bodyToMono(VOID_TYPE)
                .then()
                .doOnError(e -> log.debug("Révocation de session KernelCore sans effet: {}", e.getMessage()));
    }

    /**
     * Déballe une ApiResponse KernelCore, en laissant l'appelant choisir l'erreur métier
     * levée quand le corps est en échec (les codes d'erreur diffèrent selon le parcours).
     */
    private <T> Mono<T> unwrap(KernelApiResponse<T> response, String endpoint,
                               java.util.function.Function<String, RuntimeException> onFailure) {
        if (!response.isSuccess() || response.getData() == null) {
            String message = response.getMessage() != null && !response.getMessage().isBlank()
                    ? response.getMessage()
                    : "réponse KernelCore invalide pour " + endpoint;
            return Mono.error(onFailure.apply(message));
        }
        return Mono.just(response.getData());
    }

    /**
     * Kernel Core rend ses erreurs en enveloppe JSON. Concaténer le corps brut dans le message
     * remonté au client affichait à l'utilisateur final
     * {@code Inscription refusée: {"success":false,"data":null,"message":"A user already exists…"}} :
     * la seule information exploitable y était noyée. On n'en garde que {@code message}, et on
     * retombe sur le corps brut quand ce n'est pas du JSON (page d'erreur d'un proxy, corps vide).
     */
    static String explain(String body) {
        if (body == null || body.isBlank()) {
            return "réponse vide";
        }
        try {
            JsonNode node = ERROR_MAPPER.readTree(body);
            JsonNode message = node.get("message");
            if (message != null && message.isTextual() && !message.asText().isBlank()) {
                return message.asText();
            }
        } catch (Exception e) {
            // Corps non JSON : on rend le texte tel quel, tronqué.
        }
        return body.length() > 300 ? body.substring(0, 300) + "…" : body;
    }

}
