package com.yowyob.loyalty.api.auth;

import com.yowyob.loyalty.api.auth.dto.LoginResponse;
import com.yowyob.loyalty.api.auth.dto.SsoCallbackRequest;
import com.yowyob.loyalty.application.auth.SsoService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpCookie;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.time.Duration;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Connexion du portail par Yowyob One ID (docs/SSO-CONTRAT.md).
 *
 * Le navigateur atteint ces routes par le proxy du front ({@code /backend/*}), donc à
 * l'origine du front : le cookie du parcours y est déposé et revient avec l'appel de
 * l'adresse de retour, qui est une page du front.
 */
@RestController
@RequestMapping("/api/v1/auth/sso")
@Tag(name = "Auth SSO", description = "Connexion et inscription par Yowyob One ID (OAuth 2.0 code + PKCE)")
public class SsoController {

    /** state et vérificateur PKCE du parcours en cours : HttpOnly, jamais lisibles par le JavaScript. */
    static final String PENDING_COOKIE = "loyalty_sso";
    private static final Pattern UUID_FORMAT =
            Pattern.compile("[0-9a-fA-F]{8}(-[0-9a-fA-F]{4}){3}-[0-9a-fA-F]{12}");
    private static final Duration PENDING_TTL = Duration.ofMinutes(10);

    private final SsoService ssoService;

    public SsoController(SsoService ssoService) {
        this.ssoService = ssoService;
    }

    @GetMapping("/start")
    @Operation(summary = "Démarrer la connexion SSO", description = "Redirige vers Yowyob One ID. prompt=create "
            + "ouvre la création de compte, prompt=login redemande la connexion, prompt=select_account le choix de "
            + "l'organisation. organization_id et agency_id ouvrent directement ce contexte s'il est permis. "
            + "Dépose le cookie HttpOnly du parcours.")
    public Mono<ResponseEntity<Void>> start(@RequestParam(required = false) String prompt,
                                            @RequestParam(name = "organization_id", required = false) String organizationId,
                                            @RequestParam(name = "agency_id", required = false) String agencyId) {
        if (!ssoService.isConfigured()) {
            // Redirection RELATIVE : elle se résout sur l'origine du front, derrière son proxy.
            return Mono.just(redirect("/login?error=sso-unavailable", null));
        }
        SsoService.LoginStart start = ssoService.start(SsoService.Prompt.parse(prompt),
                uuidOrNull(organizationId), uuidOrNull(agencyId));
        SsoService.PendingLogin pending = start.pending();
        return Mono.just(redirect(start.authorizeUrl(),
                pendingCookie(pending.state() + "." + pending.verifier(), PENDING_TTL)));
    }

    @PostMapping("/callback")
    @Operation(summary = "Finaliser la connexion SSO", description = "Appelé par la page de retour du front avec "
            + "le code et le state reçus. Vérifie le state, échange le code au noyau et renvoie la session "
            + "(JWT, refresh token, organisation active à passer en X-Organization-Id).")
    public Mono<ResponseEntity<LoginResponse>> callback(@Valid @RequestBody SsoCallbackRequest request,
                                                        ServerWebExchange exchange) {
        SsoService.PendingLogin pending = readPending(exchange.getRequest().getCookies().getFirst(PENDING_COOKIE));
        // Le parcours est consommé quoi qu'il arrive : un code ne se rejoue pas.
        exchange.getResponse().addCookie(pendingCookie("", Duration.ZERO));
        return ssoService.complete(request.code(), request.state(), pending)
                .map(result -> ResponseEntity.ok()
                        .header(HttpHeaders.CACHE_CONTROL, "no-store")
                        .body(new LoginResponse(result)));
    }

    @GetMapping("/logout")
    @Operation(summary = "Fermer la session Yowyob One ID", description = "À ouvrir dans le navigateur après "
            + "POST /api/v1/auth/logout et la purge de la session locale : redirige vers la déconnexion du portail, "
            + "qui ramène sur la page de connexion du front.")
    public Mono<ResponseEntity<Void>> logout() {
        if (!ssoService.isConfigured()) {
            return Mono.just(redirect("/login", null));
        }
        return Mono.just(redirect(ssoService.logoutUrl(), null));
    }

    /**
     * Un identifiant mal formé est ignoré plutôt que refusé : l'appelant est un lien posé dans une
     * autre application, la personne doit pouvoir se connecter quand même.
     */
    static UUID uuidOrNull(String value) {
        if (value == null || !UUID_FORMAT.matcher(value).matches()) {
            return null;
        }
        return UUID.fromString(value);
    }

    private static ResponseEntity<Void> redirect(String location, ResponseCookie cookie) {
        ResponseEntity.BodyBuilder builder = ResponseEntity.status(HttpStatus.FOUND)
                .header(HttpHeaders.LOCATION, location)
                .header(HttpHeaders.CACHE_CONTROL, "no-store");
        if (cookie != null) {
            builder.header(HttpHeaders.SET_COOKIE, cookie.toString());
        }
        return builder.build();
    }

    /**
     * SameSite=Lax est NÉCESSAIRE : le retour depuis Yowyob One ID est une navigation venant
     * d'un autre site, un cookie Strict n'y serait pas renvoyé.
     */
    private ResponseCookie pendingCookie(String value, Duration maxAge) {
        return ResponseCookie.from(PENDING_COOKIE, value)
                .httpOnly(true)
                .secure(ssoService.isSecureRedirect())
                .sameSite("Lax")
                .path("/")
                .maxAge(maxAge)
                .build();
    }

    static SsoService.PendingLogin readPending(HttpCookie cookie) {
        if (cookie == null || cookie.getValue() == null) {
            return null;
        }
        String[] parts = cookie.getValue().split("\\.", -1);
        if (parts.length != 2 || parts[0].isBlank() || parts[1].isBlank()) {
            return null;
        }
        return new SsoService.PendingLogin(parts[0], parts[1]);
    }
}
