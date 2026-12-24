package com.yowyob.loyalty.api.auth.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.yowyob.loyalty.application.auth.AuthService;
import com.yowyob.loyalty.infrastructure.kernelcore.dto.KernelSession;

/**
 * Session ouverte à l'issue de la connexion SSO : {@code token} + organisation active
 * (organizationId à renvoyer par le client dans le header X-Organization-Id).
 *
 * Elle porte aussi la durée de vie de la session et le refresh token, pour que le client
 * rafraîchisse avant expiration au lieu de découvrir la fin de session sur un 401.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record LoginResponse(
        String token,
        String organizationId,
        String organizationCode,
        String organizationName,
        String agencyId,
        String refreshToken,
        Integer expiresInSeconds,
        Integer refreshExpiresInSeconds,
        Boolean emailVerified
) {
    public LoginResponse(AuthService.AuthResult result) {
        this(result.token(), result.organizationId(), result.organizationCode(), result.organizationName(),
                result.agencyId(),
                session(result).refreshToken(), session(result).expiresInSeconds(),
                session(result).refreshExpiresInSeconds(), session(result).emailVerified());
    }

    private static KernelSession session(AuthService.AuthResult result) {
        return result.session() != null ? result.session() : KernelSession.UNKNOWN;
    }
}
