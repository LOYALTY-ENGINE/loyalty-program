package com.yowyob.loyalty.infrastructure.kernelcore.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/**
 * Charge utile de POST /api/auth/switch-context : une nouvelle session (200), ou
 * {@code nextStep = CONFIRM_MFA} (202) quand le contexte visé exige un second facteur que la
 * session en cours n'a pas prouvé.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record KernelSwitchedContextDto(
        String nextStep,
        String selectedOrganizationId,
        String selectedAgencyId,
        Session session
) {
    public boolean mfaRequired() {
        return "CONFIRM_MFA".equals(nextStep);
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Session(String accessToken, Integer expiresInSeconds, String refreshToken,
                          Integer refreshExpiresInSeconds) {
    }
}
