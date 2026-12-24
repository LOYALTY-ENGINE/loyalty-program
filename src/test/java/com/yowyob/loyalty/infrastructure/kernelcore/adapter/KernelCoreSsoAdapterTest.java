package com.yowyob.loyalty.infrastructure.kernelcore.adapter;

import com.yowyob.loyalty.shared.exception.KernelCoreUnavailableException;
import com.yowyob.loyalty.shared.exception.SsoLoginFailedException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.util.UriComponentsBuilder;
import reactor.core.publisher.Mono;
import reactor.netty.DisposableServer;
import reactor.netty.http.server.HttpServer;
import reactor.test.StepVerifier;

import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** POST /oauth2/token tel que l'attend le noyau : client_secret_post, formulaire urlencodé. */
class KernelCoreSsoAdapterTest {

    private DisposableServer server;

    @AfterEach
    void stop() {
        if (server != null) server.disposeNow();
    }

    private KernelCoreSsoAdapter adapterAgainst(int status, String json, AtomicReference<String> body,
                                                AtomicReference<String> contentType) {
        server = HttpServer.create().port(0)
                .route(routes -> routes.post("/oauth2/token", (req, res) -> {
                    contentType.set(req.requestHeaders().get("Content-Type"));
                    return req.receive().aggregate().asString(StandardCharsets.UTF_8)
                            .doOnNext(body::set)
                            .then(res.status(status).header("Content-Type", "application/json")
                                    .sendString(Mono.just(json)).then());
                }))
                .bindNow();
        WebClient client = WebClient.builder().baseUrl("http://localhost:" + server.port()).build();
        return new KernelCoreSsoAdapter(client, "loyality-program", "s3cr+t/=");
    }

    @Test
    void sendsClientCredentialsCodeAndVerifierInTheForm() {
        AtomicReference<String> body = new AtomicReference<>();
        AtomicReference<String> contentType = new AtomicReference<>();
        KernelCoreSsoAdapter adapter = adapterAgainst(200, """
                {"access_token":"jwt","token_type":"Bearer","expires_in":900,"refresh_token":"rt",
                 "refresh_expires_in":1209600,"scope":"openid","tenant_id":"t-1","organization_id":"o-1","agency_id":"a-1","user_id":"u-1"}
                """, body, contentType);

        StepVerifier.create(adapter.exchangeCode("code-1", "http://localhost:3000/auth/callback", "verifier-1"))
                .assertNext(tokens -> {
                    assertEquals("jwt", tokens.accessToken());
                    assertEquals("rt", tokens.refreshToken());
                    assertEquals(900, tokens.expiresIn());
                    assertEquals(1_209_600, tokens.refreshExpiresIn());
                    assertEquals("t-1", tokens.tenantId());
                    assertEquals("o-1", tokens.organizationId());
                    assertEquals("a-1", tokens.agencyId());
                })
                .verifyComplete();

        assertTrue(contentType.get().startsWith("application/x-www-form-urlencoded"));
        var form = UriComponentsBuilder.fromUriString("http://x/?" + body.get()).build().getQueryParams();
        assertEquals("authorization_code", form.getFirst("grant_type"));
        assertEquals("loyality-program", form.getFirst("client_id"));
        // La clé est encodée dans le corps : « + », « / » et « = » y passent sans ambiguïté.
        assertEquals("s3cr%2Bt%2F%3D", form.getFirst("client_secret"));
        assertEquals("code-1", form.getFirst("code"));
        assertEquals("verifier-1", form.getFirst("code_verifier"));
        assertEquals("http%3A%2F%2Flocalhost%3A3000%2Fauth%2Fcallback", form.getFirst("redirect_uri"));
    }

    @Test
    void mapsAnInvalidGrantToARetryableLoginFailure() {
        KernelCoreSsoAdapter adapter = adapterAgainst(400, "{\"error\":\"invalid_grant\"}",
                new AtomicReference<>(), new AtomicReference<>());

        StepVerifier.create(adapter.exchangeCode("deja-utilise", "http://localhost:3000/auth/callback", "v"))
                .expectErrorSatisfies(e -> {
                    assertTrue(e instanceof SsoLoginFailedException);
                    assertTrue(e.getMessage().contains("invalid_grant"));
                })
                .verify();
    }

    @Test
    void mapsAServerErrorToKernelCoreUnavailable() {
        KernelCoreSsoAdapter adapter = adapterAgainst(503, "{}", new AtomicReference<>(), new AtomicReference<>());

        StepVerifier.create(adapter.exchangeCode("code", "http://localhost:3000/auth/callback", "v"))
                .expectError(KernelCoreUnavailableException.class)
                .verify();
    }

    @Test
    void readsTheOAuthErrorCodeOnly() {
        assertEquals("invalid_client", KernelCoreSsoAdapter.oauthError("{\"error\":\"invalid_client\"}"));
        assertNull(KernelCoreSsoAdapter.oauthError("<html>502</html>"));
        assertNull(KernelCoreSsoAdapter.oauthError(""));
    }
}
