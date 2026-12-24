package com.yowyob.loyalty.infrastructure.kernelcore.adapter;

import com.yowyob.loyalty.application.auth.WorkContextService;
import com.yowyob.loyalty.shared.exception.ContextNotAvailableException;
import com.yowyob.loyalty.shared.exception.KernelCoreUnavailableException;
import com.yowyob.loyalty.shared.exception.SessionExpiredException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;
import reactor.netty.DisposableServer;
import reactor.netty.http.server.HttpServer;
import reactor.netty.http.server.HttpServerRequest;
import reactor.netty.http.server.HttpServerResponse;
import reactor.test.StepVerifier;

import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Contrat de me/contexts et switch-context (cahier SSO, section 7), lu à travers WorkContextService. */
class KernelCoreContextAdapterTest {

    private static final UUID TENANT = UUID.randomUUID();
    private static final UUID ORGANIZATION = UUID.randomUUID();

    private final AtomicReference<String> authorization = new AtomicReference<>();
    private final AtomicReference<String> body = new AtomicReference<>();
    private DisposableServer server;

    @AfterEach
    void stop() {
        if (server != null) server.disposeNow();
    }

    private WorkContextService serviceAgainst(int status, String json) {
        server = HttpServer.create().port(0)
                .route(routes -> routes
                        .get("/api/auth/me/contexts", (req, res) -> answer(req, res, status, json))
                        .post("/api/auth/switch-context", (req, res) -> answer(req, res, status, json)))
                .bindNow();
        return new WorkContextService(new KernelCoreContextAdapter(
                WebClient.create("http://localhost:" + server.port())));
    }

    private Mono<Void> answer(HttpServerRequest req, HttpServerResponse res, int status, String json) {
        authorization.set(req.requestHeaders().get("Authorization"));
        return req.receive().aggregate().asString().doOnNext(body::set)
                .then(res.status(status).header("Content-Type", "application/json")
                        .sendString(Mono.just(json)).then());
    }

    @Test
    void listsOrganizationsAndLeavesOutSpacesWithoutOne() {
        WorkContextService service = serviceAgainst(200, """
                {"success":true,"data":{"application":{"clientId":"x"},"contexts":[
                  {"tenantId":"t","organizationId":"o","organizationName":"Excellence","organizationWide":true,
                   "agencies":[{"agencyId":"a","name":"Centre","headquarter":true}],
                   "eligible":false,"reason":"non souscrit","current":true},
                  {"tenantId":"t2","organizationId":null,"eligible":true}]}}
                """);

        StepVerifier.create(service.list("jwt")).assertNext(contexts -> {
            assertEquals(1, contexts.size());
            assertEquals("Excellence", contexts.get(0).organizationName());
            assertEquals("a", contexts.get(0).agencies().get(0).agencyId());
            assertFalse(contexts.get(0).eligible());
            assertEquals("non souscrit", contexts.get(0).reason());
        }).verifyComplete();
        assertEquals("Bearer jwt", authorization.get());
    }

    @Test
    void returnsTheNewSessionOfTheChosenContext() {
        WorkContextService service = serviceAgainst(200, """
                {"success":true,"data":{"selectedOrganizationId":"org-2","selectedAgencyId":"ag-2",
                 "session":{"accessToken":"jwt-2","expiresInSeconds":900,"refreshToken":"rt-2"}}}
                """);

        StepVerifier.create(service.switchTo("jwt", TENANT, ORGANIZATION, null)).assertNext(result -> {
            assertFalse(result.mfaRequired());
            assertEquals("jwt-2", result.session().token());
            assertEquals("org-2", result.session().organizationId());
            assertEquals("ag-2", result.session().agencyId());
            assertEquals("rt-2", result.session().session().refreshToken());
        }).verifyComplete();
        assertTrue(body.get().contains(TENANT.toString()));
        assertTrue(body.get().contains(ORGANIZATION.toString()));
    }

    @Test
    void reportsThatASecondFactorIsRequired() {
        WorkContextService service = serviceAgainst(202,
                "{\"success\":true,\"data\":{\"nextStep\":\"CONFIRM_MFA\",\"mfaToken\":\"m\"}}");

        StepVerifier.create(service.switchTo("jwt", TENANT, ORGANIZATION, null)).assertNext(result -> {
            assertTrue(result.mfaRequired());
            assertNull(result.session());
        }).verifyComplete();
    }

    @Test
    void keepsTheReasonOfARefusal() {
        WorkContextService service = serviceAgainst(403,
                "{\"success\":false,\"message\":\"Agence fermée\",\"errorCode\":\"AGENCY_NOT_AVAILABLE\"}");

        StepVerifier.create(service.switchTo("jwt", TENANT, ORGANIZATION, null))
                .expectErrorSatisfies(e -> {
                    assertTrue(e instanceof ContextNotAvailableException);
                    assertTrue(e.getMessage().contains("Agence fermée"));
                }).verify();
    }

    @Test
    void distinguishesAnExpiredSessionFromAnUnusableKernel() {
        StepVerifier.create(serviceAgainst(401, "{}").list("jwt")).expectError(SessionExpiredException.class).verify();
        server.disposeNow();
        StepVerifier.create(serviceAgainst(404, "{}").list("jwt"))
                .expectError(KernelCoreUnavailableException.class).verify();
        server.disposeNow();
        StepVerifier.create(serviceAgainst(200, "{\"success\":true,\"data\":{}}")
                        .switchTo("jwt", TENANT, ORGANIZATION, null))
                .expectError(KernelCoreUnavailableException.class).verify();
    }
}
