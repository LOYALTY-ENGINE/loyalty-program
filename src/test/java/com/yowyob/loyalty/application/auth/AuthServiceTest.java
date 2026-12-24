package com.yowyob.loyalty.application.auth;

import com.yowyob.loyalty.infrastructure.kernelcore.adapter.KernelCoreActorAdapter;
import com.yowyob.loyalty.infrastructure.kernelcore.adapter.KernelCoreAuthAdapter;
import com.yowyob.loyalty.infrastructure.kernelcore.adapter.KernelCoreTenantAdapter;
import com.yowyob.loyalty.infrastructure.kernelcore.dto.KernelBusinessActorDto;
import com.yowyob.loyalty.infrastructure.kernelcore.dto.KernelOrganizationDto;
import com.yowyob.loyalty.infrastructure.kernelcore.dto.KernelSession;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Ouverture de session à partir des jetons SSO. L'organisation (= "tenant" pour ce backend)
 * est choisie sur Yowyob One ID ; un compte qui vient d'être créé n'en a aucune, et reçoit
 * alors un espace de travail provisionné à sa première connexion.
 */
public class AuthServiceTest {

    private static final KernelSession SESSION = new KernelSession("refresh", 900, 1_209_600, null);

    private KernelCoreActorAdapter kernelCoreActorAdapter;
    private KernelCoreTenantAdapter kernelCoreTenantAdapter;
    private AuthService authService;

    @BeforeEach
    void setup() {
        kernelCoreActorAdapter = Mockito.mock(KernelCoreActorAdapter.class);
        kernelCoreTenantAdapter = Mockito.mock(KernelCoreTenantAdapter.class);
        authService = new AuthService(Mockito.mock(KernelCoreAuthAdapter.class), kernelCoreActorAdapter,
                kernelCoreTenantAdapter);
    }

    @Test
    void keepsTheOrganizationChosenOnYowyobOneId() {
        StepVerifier.create(authService.openSession("jwt-token", "org-choisie", "agence-choisie", SESSION))
                .assertNext(result -> {
                    assertEquals("jwt-token", result.token());
                    assertEquals("org-choisie", result.organizationId());
                    assertEquals(SESSION, result.session());
                })
                .verifyComplete();

        verify(kernelCoreTenantAdapter, never()).createOrganization(anyString(), any(), anyString(), anyString(),
                anyString());
    }

    @Test
    void provisionsDefaultOrganizationForAnAccountWithoutOrganization() {
        KernelBusinessActorDto actor = new KernelBusinessActorDto();
        actor.setId(UUID.randomUUID());
        actor.setName("Admin X");
        when(kernelCoreActorAdapter.getMyProfile("jwt-token")).thenReturn(Mono.just(actor));
        KernelOrganizationDto createdOrg = new KernelOrganizationDto();
        createdOrg.setId(UUID.randomUUID());
        createdOrg.setCode("ORG-TEST");
        createdOrg.setDisplayName("Admin X");
        when(kernelCoreTenantAdapter.createOrganization(Mockito.eq("jwt-token"), Mockito.eq(actor.getId()),
                anyString(), Mockito.eq("Admin X"), Mockito.eq("Admin X")))
                .thenReturn(Mono.just(createdOrg));

        StepVerifier.create(authService.openSession("jwt-token", null, null, SESSION))
                .assertNext(result -> {
                    assertEquals("jwt-token", result.token());
                    assertEquals(createdOrg.getId().toString(), result.organizationId());
                    assertEquals("ORG-TEST", result.organizationCode());
                    assertEquals(SESSION, result.session());
                })
                .verifyComplete();
    }
}
