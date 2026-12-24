package com.yowyob.loyalty.application.auth;

import com.yowyob.loyalty.infrastructure.kernelcore.adapter.KernelCoreActorAdapter;
import com.yowyob.loyalty.infrastructure.kernelcore.adapter.KernelCoreAuthAdapter;
import com.yowyob.loyalty.infrastructure.kernelcore.adapter.KernelCoreTenantAdapter;
import com.yowyob.loyalty.infrastructure.kernelcore.dto.KernelIssuedAuthChallengeDto;
import com.yowyob.loyalty.infrastructure.kernelcore.dto.KernelSession;
import com.yowyob.loyalty.infrastructure.kernelcore.dto.KernelRefreshTokenResponseDto;
import com.yowyob.loyalty.infrastructure.kernelcore.dto.KernelUserAccountDto;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

import java.util.UUID;

/**
 * Session des administrateurs de tenant, adossée à KernelCore auth-core.
 *
 * La connexion et l'inscription se font sur Yowyob One ID (SSO, voir {@link SsoService} et
 * docs/SSO-CONTRAT.md) : ce service ouvre la session à partir des jetons obtenus, puis gère
 * son cycle de vie (rafraîchissement, déconnexion) et les liens reçus par email
 * (réinitialisation du mot de passe, vérification de l'adresse).
 *
 * Le modèle multi-tenant de ce backend associe un "tenant" loyalty à une organisation
 * KernelCore : l'organisation de la session est propagée par le client (header
 * X-Organization-Id) sur les appels suivants — voir TenantResolutionFilter.
 */
@Service
public class AuthService {

    private static final Logger log = LoggerFactory.getLogger(AuthService.class);

    private final KernelCoreAuthAdapter kernelCoreAuthAdapter;
    private final KernelCoreActorAdapter kernelCoreActorAdapter;
    private final KernelCoreTenantAdapter kernelCoreTenantAdapter;

    public AuthService(KernelCoreAuthAdapter kernelCoreAuthAdapter, KernelCoreActorAdapter kernelCoreActorAdapter,
                       KernelCoreTenantAdapter kernelCoreTenantAdapter) {
        this.kernelCoreAuthAdapter = kernelCoreAuthAdapter;
        this.kernelCoreActorAdapter = kernelCoreActorAdapter;
        this.kernelCoreTenantAdapter = kernelCoreTenantAdapter;
    }

    /**
     * Ouvre la session à partir des jetons remis par le SSO.
     *
     * @param organizationId organisation choisie sur Yowyob One ID ; absente pour un compte
     *                       fraîchement inscrit, qui n'appartient encore à aucune organisation :
     *                       on lui en provisionne une, comme le faisait le premier login.
     * @param agencyId       agence choisie, absente quand la session couvre toute l'organisation
     */
    public Mono<AuthResult> openSession(String accessToken, String organizationId, String agencyId,
                                        KernelSession session) {
        if (organizationId == null || organizationId.isBlank()) {
            return provisionDefaultOrganization(accessToken, session);
        }
        return Mono.just(new AuthResult(accessToken, organizationId, null, null, agencyId, session));
    }

    /**
     * Auto-provisionnement d'un espace de travail à la première connexion d'un compte inscrit
     * en self-service : GET /api/actors/me (businessActorId) puis POST /api/organizations.
     */
    private Mono<AuthResult> provisionDefaultOrganization(String accessToken, KernelSession session) {
        return kernelCoreActorAdapter.getMyProfile(accessToken)
                .flatMap(actor -> {
                    String suffix = UUID.randomUUID().toString().substring(0, 8).toUpperCase();
                    String code = "ORG-" + suffix;
                    String name = actor.getName() != null && !actor.getName().isBlank() ? actor.getName() : code;
                    return kernelCoreTenantAdapter.createOrganization(accessToken, actor.getId(), code, name, name);
                })
                .map(org -> new AuthResult(accessToken, org.getId().toString(), org.getCode(), org.resolveName(), null, session));
    }

    /**
     * @param session durée de vie et refresh token émis par KernelCore, à propager au client
     *                pour qu'il rafraîchisse avant expiration plutôt que sur un 401.
     */
    public record AuthResult(String token, String organizationId, String organizationCode, String organizationName,
                             String agencyId, KernelSession session) {
    }

    // ── Cycle de vie des credentials ─────────────────────────────────────────────────

    /** Dernière étape du parcours « mot de passe oublié » : le jeton vient du lien reçu par email. */
    public Mono<KernelUserAccountDto> resetPassword(String resetToken, String newPassword) {
        return kernelCoreAuthAdapter.resetPassword(resetToken, newPassword);
    }

    /** Changement de mot de passe depuis le portail, par l'utilisateur déjà connecté. */
    public Mono<KernelUserAccountDto> changePassword(String accessToken, String currentPassword, String newPassword) {
        return kernelCoreAuthAdapter.changePassword(accessToken, currentPassword, newPassword);
    }

    /**
     * Renvoi du mail de vérification : sans session, puisqu'un compte non vérifié ne peut
     * précisément pas se connecter. Réponse neutre : remonter un « compte inconnu » ferait de
     * ce formulaire un oracle d'énumération d'adresses.
     */
    public Mono<PasswordResetRequest> resendEmailVerification(String email) {
        return kernelCoreAuthAdapter.resendEmailVerification(email)
                .doOnNext(AuthService::warnIfNotDelivered)
                .map(PasswordResetRequest::issued);
    }

    /**
     * PREVIEW_ONLY signifie que KernelCore n'a aucun provider SMTP configuré : le jeton a bien
     * été émis mais aucun email ne partira, et l'utilisateur attendra un message qui n'arrivera
     * jamais. Invisible côté client (réponse volontairement neutre), donc tracé ici.
     */
    private static void warnIfNotDelivered(KernelIssuedAuthChallengeDto challenge) {
        if ("PREVIEW_ONLY".equalsIgnoreCase(challenge.getDeliveryMode())) {
            log.warn("KernelCore a émis un défi en mode PREVIEW_ONLY : aucun email ne sera envoyé "
                    + "(provider SMTP non configuré côté KernelCore)");
        }
    }

    /** Confirmation de l'adresse email à partir du jeton porté par le lien reçu. */
    public Mono<KernelUserAccountDto> confirmEmailVerification(String verificationToken) {
        return kernelCoreAuthAdapter.confirmEmailVerification(verificationToken);
    }

    // ── Cycle de vie de la session ───────────────────────────────────────────────────

    /** Échange un refresh token contre une nouvelle paire de jetons (l'ancien est révoqué). */
    public Mono<KernelRefreshTokenResponseDto> refresh(String refreshToken) {
        return kernelCoreAuthAdapter.refresh(refreshToken);
    }

    /**
     * Déconnexion best-effort : le client purge ses jetons dans tous les cas, une panne
     * KernelCore ne doit pas laisser l'utilisateur coincé dans une session qu'il veut quitter.
     */
    public Mono<Void> logout(String accessToken, String refreshToken) {
        return kernelCoreAuthAdapter.logout(accessToken, refreshToken)
                .onErrorResume(e -> Mono.empty());
    }

    /**
     * Issue d'une demande de renvoi de vérification, sans jamais
     * révéler si un compte correspond.
     *
     * @param deliveryMode EMAIL/SMTP quand KernelCore a réellement envoyé le message,
     *                     PREVIEW_ONLY quand aucun provider SMTP n'est configuré chez lui —
     *                     dans ce cas aucun email ne partira, symptôme à surveiller en prod.
     */
    public record PasswordResetRequest(String deliveryMode, Integer expiresInSeconds) {

        static PasswordResetRequest issued(KernelIssuedAuthChallengeDto challenge) {
            return new PasswordResetRequest(challenge.getDeliveryMode(), challenge.getExpiresInSeconds());
        }
    }
}
