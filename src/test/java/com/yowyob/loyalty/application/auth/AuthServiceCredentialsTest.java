package com.yowyob.loyalty.application.auth;

import com.yowyob.loyalty.infrastructure.kernelcore.adapter.KernelCoreActorAdapter;
import com.yowyob.loyalty.infrastructure.kernelcore.adapter.KernelCoreAuthAdapter;
import com.yowyob.loyalty.infrastructure.kernelcore.adapter.KernelCoreTenantAdapter;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

import static org.mockito.Mockito.when;

/** Cycle de vie de la session : la déconnexion ne doit jamais bloquer l'utilisateur. */
public class AuthServiceCredentialsTest {

    private KernelCoreAuthAdapter kernelCoreAuthAdapter;
    private AuthService authService;

    @BeforeEach
    void setup() {
        kernelCoreAuthAdapter = Mockito.mock(KernelCoreAuthAdapter.class);
        authService = new AuthService(kernelCoreAuthAdapter,
                Mockito.mock(KernelCoreActorAdapter.class), Mockito.mock(KernelCoreTenantAdapter.class));
    }

    /** Une déconnexion ne doit jamais échouer côté portail, même si KernelCore est en panne. */
    @Test
    void logoutSucceedsEvenWhenKernelCoreFails() {
        when(kernelCoreAuthAdapter.logout("jwt", "refresh"))
                .thenReturn(Mono.error(new IllegalStateException("KernelCore down")));

        StepVerifier.create(authService.logout("jwt", "refresh")).verifyComplete();
    }
}
