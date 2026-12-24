package com.yowyob.loyalty.application.auth;

import com.yowyob.loyalty.infrastructure.kernelcore.adapter.KernelCoreContextAdapter;
import com.yowyob.loyalty.infrastructure.kernelcore.dto.KernelSession;
import com.yowyob.loyalty.infrastructure.kernelcore.dto.KernelSwitchContextRequestDto;
import com.yowyob.loyalty.infrastructure.kernelcore.dto.KernelSwitchedContextDto;
import com.yowyob.loyalty.infrastructure.kernelcore.dto.KernelWorkContextDto;
import com.yowyob.loyalty.shared.exception.KernelCoreUnavailableException;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

import java.util.List;
import java.util.UUID;

/** Changement d'organisation ou d'agence avec la session en cours, sans se reconnecter. */
@Service
public class WorkContextService {

    private final KernelCoreContextAdapter contextAdapter;

    public WorkContextService(KernelCoreContextAdapter contextAdapter) {
        this.contextAdapter = contextAdapter;
    }

    /**
     * Un tenant loyalty est une organisation KernelCore : un espace sans organisation n'ouvre
     * rien ici, il n'est donc pas proposé.
     */
    public Mono<List<KernelWorkContextDto>> list(String accessToken) {
        return contextAdapter.listContexts(accessToken)
                .map(contexts -> contexts.stream().filter(c -> c.organizationId() != null).toList());
    }

    public Mono<SwitchResult> switchTo(String accessToken, UUID tenantId, UUID organizationId, UUID agencyId) {
        return contextAdapter.switchContext(accessToken,
                        new KernelSwitchContextRequestDto(tenantId, organizationId, agencyId))
                .map(WorkContextService::toResult);
    }

    private static SwitchResult toResult(KernelSwitchedContextDto switched) {
        if (switched.mfaRequired()) {
            return SwitchResult.MFA_REQUIRED;
        }
        KernelSwitchedContextDto.Session session = switched.session();
        if (session == null || session.accessToken() == null || switched.selectedOrganizationId() == null) {
            throw new KernelCoreUnavailableException("Réponse KernelCore invalide pour /api/auth/switch-context");
        }
        return new SwitchResult(new AuthService.AuthResult(session.accessToken(),
                switched.selectedOrganizationId(), null, null, switched.selectedAgencyId(),
                new KernelSession(session.refreshToken(), session.expiresInSeconds(),
                        session.refreshExpiresInSeconds(), null)));
    }

    /** @param session nouvelle session, ou {@code null} si un second facteur est exigé avant le changement */
    public record SwitchResult(AuthService.AuthResult session) {

        static final SwitchResult MFA_REQUIRED = new SwitchResult(null);

        public boolean mfaRequired() {
            return session == null;
        }
    }
}
