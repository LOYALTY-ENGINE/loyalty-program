package com.yowyob.loyalty.application.auth;

import com.yowyob.loyalty.infrastructure.kernelcore.adapter.KernelCoreSsoAdapter;
import com.yowyob.loyalty.infrastructure.kernelcore.config.KernelCoreProperties;
import com.yowyob.loyalty.infrastructure.kernelcore.dto.KernelSession;
import com.yowyob.loyalty.shared.exception.SsoLoginFailedException;
import com.yowyob.loyalty.shared.exception.SsoUnavailableException;
import org.springframework.stereotype.Service;
import org.springframework.web.util.UriComponentsBuilder;
import reactor.core.publisher.Mono;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.Locale;
import java.util.UUID;

/**
 * Connexion par Yowyob One ID : OAuth 2.0 code d'autorisation + PKCE (RFC 6749 §4.1,
 * RFC 7636), contrat dans docs/SSO-CONTRAT.md.
 *
 * <ol>
 *   <li>{@link #start} : URL du portail, plus un {@link PendingLogin} (state + vérificateur
 *       PKCE) que le contrôleur garde dans un cookie HttpOnly du navigateur ;</li>
 *   <li>le portail renvoie le navigateur sur l'adresse de retour avec {@code code} et
 *       {@code state} ;</li>
 *   <li>{@link #complete} : vérifie le state, échange le code au noyau avec la clé de
 *       l'application cliente, et ouvre la session ;</li>
 *   <li>{@link #logoutUrl} : ferme aussi la session Yowyob One ID à la déconnexion.</li>
 * </ol>
 */
@Service
public class SsoService {

    public enum Prompt {
        /** Redemander la connexion même si une session Yowyob One ID est ouverte. */
        LOGIN,
        /** Ouvrir directement la création de compte. */
        CREATE,
        /** Montrer le choix de l'organisation et de l'agence, même si la session en a déjà une. */
        SELECT_ACCOUNT;

        public static Prompt parse(String value) {
            if ("login".equalsIgnoreCase(value)) return LOGIN;
            if ("create".equalsIgnoreCase(value)) return CREATE;
            if ("select_account".equalsIgnoreCase(value)) return SELECT_ACCOUNT;
            return null;
        }
    }

    /** Parcours en cours : ne doit jamais atteindre le JavaScript du navigateur. */
    public record PendingLogin(String state, String verifier) {}

    public record LoginStart(String authorizeUrl, PendingLogin pending) {}

    private static final SecureRandom RANDOM = new SecureRandom();
    private static final Base64.Encoder BASE64URL = Base64.getUrlEncoder().withoutPadding();

    private final KernelCoreProperties.Sso sso;
    private final String clientId;
    private final KernelCoreSsoAdapter ssoAdapter;
    private final AuthService authService;

    public SsoService(KernelCoreProperties properties, KernelCoreSsoAdapter ssoAdapter, AuthService authService) {
        this.sso = properties.getSso();
        this.clientId = properties.getServiceClientId();
        this.ssoAdapter = ssoAdapter;
        this.authService = authService;
    }

    public boolean isConfigured() {
        return sso.isConfigured();
    }

    /**
     * Étape 1 : boutons « Connexion » ({@code prompt} absent ou LOGIN) et « Créer un compte » (CREATE),
     * ou arrivée depuis une autre application Yowyob.
     *
     * @param organizationId organisation à ouvrir directement, ou {@code null}. Ce n'est qu'un souhait :
     *                       le noyau refuse celle où la personne n'a pas de place.
     * @param agencyId       agence à ouvrir dans cette organisation, ou {@code null}
     */
    public LoginStart start(Prompt prompt, UUID organizationId, UUID agencyId) {
        requireConfigured();
        String verifier = randomToken(32);   // 43 caractères, RFC 7636 §4.1
        String state = randomToken(24);
        UriComponentsBuilder url = UriComponentsBuilder.fromUriString(trimSlash(sso.getPortalUrl()))
                .path("/authorize")
                .queryParam("response_type", "code")
                .queryParam("client_id", clientId)
                .queryParam("redirect_uri", sso.getRedirectUri())
                .queryParam("state", state)
                .queryParam("code_challenge", challengeOf(verifier))
                .queryParam("code_challenge_method", "S256")
                .queryParam("scope", "openid");
        if (prompt != null) {
            url.queryParam("prompt", prompt.name().toLowerCase(Locale.ROOT));
        }
        if (organizationId != null) {
            url.queryParam("organization_id", organizationId);
        }
        if (agencyId != null) {
            url.queryParam("agency_id", agencyId);
        }
        return new LoginStart(url.encode().build().toUriString(), new PendingLogin(state, verifier));
    }

    /**
     * Étape 3 : appelé avec les paramètres reçus sur l'adresse de retour et le parcours gardé
     * à l'étape 1. Le code ne sert qu'une fois : un second appel est refusé par le noyau.
     */
    public Mono<AuthService.AuthResult> complete(String code, String state, PendingLogin pending) {
        if (!sso.isConfigured()) {
            return Mono.error(unavailable());
        }
        if (pending == null) {
            return Mono.error(new SsoLoginFailedException("Aucune connexion en cours : recommencez. (login_expired)"));
        }
        if (isBlank(code) || isBlank(state) || !constantTimeEquals(state, pending.state())) {
            return Mono.error(new SsoLoginFailedException("Retour de connexion invalide : recommencez. (invalid_state)"));
        }
        return ssoAdapter.exchangeCode(code, sso.getRedirectUri(), pending.verifier())
                .flatMap(tokens -> authService.openSession(tokens.accessToken(), tokens.organizationId(), tokens.agencyId(),
                        new KernelSession(tokens.refreshToken(), tokens.expiresIn(),
                                tokens.refreshExpiresIn(), null)));
    }

    /**
     * Étape 4 : à suivre après la révocation des jetons et la purge de la session locale.
     * Sans elle, la session Yowyob One ID resterait ouverte et le prochain clic sur
     * « Connexion » reconnecterait la personne sans rien lui demander.
     */
    public String logoutUrl() {
        requireConfigured();
        return UriComponentsBuilder.fromUriString(trimSlash(sso.getPortalUrl()))
                .path("/logout")
                .queryParam("post_logout_redirect_uri", frontendOrigin() + "/login")
                .encode().build().toUriString();
    }

    /** Le front est servi à l'origine de l'adresse de retour déclarée. */
    public String frontendOrigin() {
        URI uri = URI.create(sso.getRedirectUri());
        return uri.getScheme() + "://" + uri.getRawAuthority();
    }

    /** Le cookie du parcours n'est marqué Secure qu'en https : http n'est toléré que sur localhost. */
    public boolean isSecureRedirect() {
        return sso.getRedirectUri() != null && sso.getRedirectUri().startsWith("https://");
    }

    static String challengeOf(String verifier) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(verifier.getBytes(StandardCharsets.US_ASCII));
            return BASE64URL.encodeToString(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 indisponible", e);
        }
    }

    private static String randomToken(int bytes) {
        byte[] buffer = new byte[bytes];
        RANDOM.nextBytes(buffer);
        return BASE64URL.encodeToString(buffer);
    }

    private static boolean constantTimeEquals(String a, String b) {
        return MessageDigest.isEqual(a.getBytes(StandardCharsets.UTF_8), b.getBytes(StandardCharsets.UTF_8));
    }

    private void requireConfigured() {
        if (!sso.isConfigured()) {
            throw unavailable();
        }
    }

    private static SsoUnavailableException unavailable() {
        return new SsoUnavailableException(
                "Connexion Yowyob One ID non configurée sur ce déploiement (YOWAUTH_URL, YOWAUTH_REDIRECT_URI)");
    }

    private static String trimSlash(String url) {
        return url.endsWith("/") ? url.substring(0, url.length() - 1) : url;
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
