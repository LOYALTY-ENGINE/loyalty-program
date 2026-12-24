package com.yowyob.loyalty.api.auth.dto;

import jakarta.validation.constraints.NotNull;

import java.util.UUID;

/**
 * @param tenantId espace KernelCore tel que rendu par la liste des contextes
 * @param agencyId absent : toute l'organisation
 */
public record SwitchContextRequest(@NotNull UUID tenantId, @NotNull UUID organizationId, UUID agencyId) {
}
