package com.yowyob.loyalty.application.auth;

import com.yowyob.loyalty.infrastructure.kernelcore.adapter.KernelCoreSsoAdapter;
import com.yowyob.loyalty.infrastructure.kernelcore.config.KernelCoreProperties;
import com.yowyob.loyalty.infrastructure.kernelcore.dto.KernelOAuthTokenResponseDto;
import com.yowyob.loyalty.infrastructure.kernelcore.dto.KernelSession;
import com.yowyob.loyalty.shared.exception.SsoLoginFailedException;
import com.yowyob.loyalty.shared.exception.SsoUnavailableException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.web.util.UriComponents;
import org.springframework.web.util.UriComponentsBuilder;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Contrat SSO (docs/SSO-CONTRAT.md) : ce que le portail reçoit à l'aller, ce qui est vérifié au
 * retour avant tout appel au noyau, et ce que la session reçoit après l'échange.
 */
public class SsoServiceTest {

    private static final String PORTAL = "https://auth-dev.yowyob.com";
    private static final String REDIRECT = "http://localhost:3000/auth/callback";

    private KernelCoreProperties properties;
    private KernelCoreSsoAdapter ssoAdapter;
    private AuthService authService;
    private SsoService ssoService;

    @BeforeEach
    void setup() {
        properties = new KernelCoreProperties();
        properties.setServiceClientId("loyality-program");
        properties.getSso().setPortalUrl(PORTAL + "/");
        properties.getSso().setRedirectUri(REDIRECT);
        ssoAdapter = Mockito.mock(KernelCoreSsoAdapter.class);
        authService = Mockito.mock(AuthService.class);
        ssoService = new SsoService(properties, ssoAdapter, authService);
    }

    @Test
    void buildsTheAuthorizeUrlOfTheContract() {
        SsoService.LoginStart start = ssoService.start(null, null, null);
        UriComponents url = UriComponentsBuilder.fromUriString(start.authorizeUrl()).build();

        assertEquals("https", url.getScheme());
        assertEquals("auth-dev.yowyob.com", url.getHost());
        assertEquals("/authorize", url.getPath());
        assertEquals("code", url.getQueryParams().getFirst("response_type"));
        assertEquals("loyality-program", url.getQueryParams().getFirst("client_id"));
        assertEquals(REDIRECT, url.getQueryParams().getFirst("redirect_uri"));
        assertEquals("S256", url.getQueryParams().getFirst("code_challenge_method"));
        assertEquals(start.pending().state(), url.getQueryParams().getFirst("state"));
        assertEquals(SsoService.challengeOf(start.pending().verifier()),
                url.getQueryParams().getFirst("code_challenge"));
        assertNull(url.getQueryParams().getFirst("prompt"));
        // Le vérificateur ne quitte jamais le serveur.
        assertFalse(start.authorizeUrl().contains(start.pending().verifier()));
    }

    @Test
    void verifierAndStateAreFreshAndWellFormed() {
        SsoService.PendingLogin first = ssoService.start(null, null, null).pending();
        SsoService.PendingLogin second = ssoService.start(null, null, null).pending();

        assertEquals(43, first.verifier().length());   // RFC 7636 §4.1 : 43 à 128 caractères
        assertTrue(first.verifier().matches("[A-Za-z0-9_-]+"));
        assertTrue(first.state().matches("[A-Za-z0-9_-]+"));
        assertNotEquals(first.state(), second.state());
        assertNotEquals(first.verifier(), second.verifier());
    }

    @Test
    void forwardsTheCreateAccountPrompt() {
        String url = ssoService.start(SsoService.Prompt.CREATE, null, null).authorizeUrl();
        assertEquals("create", UriComponentsBuilder.fromUriString(url).build().getQueryParams().getFirst("prompt"));
        assertEquals(SsoService.Prompt.LOGIN, SsoService.Prompt.parse("login"));
        assertNull(SsoService.Prompt.parse("none"));
    }

    @Test
    void forwardsTheRequestedOrganizationAndAgency() {
        UUID organization = UUID.randomUUID();
        UUID agency = UUID.randomUUID();

        var query = UriComponentsBuilder.fromUriString(
                ssoService.start(SsoService.Prompt.parse("select_account"), organization, agency).authorizeUrl())
                .build().getQueryParams();

        assertEquals("select_account", query.getFirst("prompt"));
        assertEquals(organization.toString(), query.getFirst("organization_id"));
        assertEquals(agency.toString(), query.getFirst("agency_id"));
    }

    @Test
    void omitsTheContextWhenNoneIsRequested() {
        String url = ssoService.start(null, null, null).authorizeUrl();
        assertFalse(url.contains("organization_id"));
        assertFalse(url.contains("agency_id"));
    }

    @Test
    void challengeIsBase64UrlOfSha256() {
        // Valeur attendue calculée indépendamment : base64url(sha256(vérificateur)), sans remplissage.
        assertEquals("xxg_MoishreIhWgWalpbm3j9BWU7KAPOzdGB1Xdqv44",
                SsoService.challengeOf("loyalty-pkce-verifier-0123456789-abcdefghijkl"));
    }

    @Test
    void refusesACallbackWithoutPendingLogin() {
        StepVerifier.create(ssoService.complete("code", "state", null))
                .expectError(SsoLoginFailedException.class)
                .verify();
        verify(ssoAdapter, never()).exchangeCode(anyString(), anyString(), anyString());
    }

    @Test
    void refusesACallbackWhoseStateDoesNotMatch() {
        SsoService.PendingLogin pending = new SsoService.PendingLogin("state-attendu", "verifier");

        StepVerifier.create(ssoService.complete("code", "state-falsifie", pending))
                .expectError(SsoLoginFailedException.class)
                .verify();
        verify(ssoAdapter, never()).exchangeCode(anyString(), anyString(), anyString());
    }

    @Test
    void exchangesTheCodeWithTheVerifierAndOpensTheSession() {
        SsoService.PendingLogin pending = new SsoService.PendingLogin("state-1", "verifier-1");
        KernelOAuthTokenResponseDto tokens = new KernelOAuthTokenResponseDto("jwt", "Bearer", 900, "refresh",
                1_209_600, "openid", "tenant-1", "org-1", "agency-1", "user-1");
        when(ssoAdapter.exchangeCode("code-1", REDIRECT, "verifier-1")).thenReturn(Mono.just(tokens));
        AuthService.AuthResult opened = new AuthService.AuthResult("jwt", "org-1", null, null, "agency-1",
                new KernelSession("refresh", 900, 1_209_600, null));
        when(authService.openSession("jwt", "org-1", "agency-1", new KernelSession("refresh", 900, 1_209_600, null)))
                .thenReturn(Mono.just(opened));

        StepVerifier.create(ssoService.complete("code-1", "state-1", pending))
                .expectNext(opened)
                .verifyComplete();
    }

    @Test
    void logoutReturnsToTheLoginPageOfTheFront() {
        String url = ssoService.logoutUrl();
        UriComponents parsed = UriComponentsBuilder.fromUriString(url).build();

        assertEquals("/logout", parsed.getPath());
        assertEquals("http://localhost:3000/login",
                parsed.getQueryParams().getFirst("post_logout_redirect_uri"));
    }

    @Test
    void isUnavailableWithoutConfiguration() {
        properties.getSso().setPortalUrl("");

        assertFalse(ssoService.isConfigured());
        assertThrows(SsoUnavailableException.class, () -> ssoService.start(null, null, null));
        StepVerifier.create(ssoService.complete("code", "state", new SsoService.PendingLogin("state", "v")))
                .expectError(SsoUnavailableException.class)
                .verify();
    }
}
