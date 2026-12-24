package com.yowyob.loyalty.infrastructure.kernelcore.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.util.List;

/**
 * Une organisation où la personne travaille (GET /api/auth/me/contexts).
 *
 * @param tenantId         espace KernelCore de l'organisation : une personne peut en avoir plusieurs,
 *                         il faut donc renvoyer celui-ci au changement et non celui de la session
 * @param organizationWide la session peut couvrir toute l'organisation ; sinon choisir une agence
 * @param eligible         l'organisation ouvre cette application ; sinon {@code reason} dit pourquoi
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record KernelWorkContextDto(
        String tenantId,
        String organizationId,
        String organizationCode,
        String organizationName,
        boolean organizationWide,
        List<Agency> agencies,
        boolean eligible,
        String reason,
        boolean current
) {
    public KernelWorkContextDto {
        agencies = agencies == null ? List.of() : List.copyOf(agencies);
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Agency(String agencyId, String code, String name, boolean headquarter) {
    }
}
