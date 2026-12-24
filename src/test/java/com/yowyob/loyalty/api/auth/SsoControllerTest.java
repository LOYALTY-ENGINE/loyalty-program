package com.yowyob.loyalty.api.auth;

import com.yowyob.loyalty.application.auth.SsoService;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpCookie;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/** Lecture du cookie du parcours : un cookie absent ou abîmé vaut « aucune connexion en cours ». */
class SsoControllerTest {

    @Test
    void readsStateAndVerifierFromTheCookie() {
        SsoService.PendingLogin pending = SsoController.readPending(
                new HttpCookie(SsoController.PENDING_COOKIE, "state-1.verifier-1"));
        assertEquals("state-1", pending.state());
        assertEquals("verifier-1", pending.verifier());
    }

    @Test
    void ignoresAMalformedContextIdentifier() {
        String id = "7d68221a-1ac7-4b82-8a89-79d3e75424f4";
        assertEquals(id, SsoController.uuidOrNull(id).toString());
        assertNull(SsoController.uuidOrNull(null));
        assertNull(SsoController.uuidOrNull("1-1-1-1-1"));
        assertNull(SsoController.uuidOrNull(id + "&prompt=none"));
    }

    @Test
    void treatsAMissingOrMalformedCookieAsNoPendingLogin() {
        assertNull(SsoController.readPending(null));
        assertNull(SsoController.readPending(new HttpCookie(SsoController.PENDING_COOKIE, "")));
        assertNull(SsoController.readPending(new HttpCookie(SsoController.PENDING_COOKIE, "sans-point")));
        assertNull(SsoController.readPending(new HttpCookie(SsoController.PENDING_COOKIE, "a.b.c")));
        assertNull(SsoController.readPending(new HttpCookie(SsoController.PENDING_COOKIE, ".verifier")));
    }
}
