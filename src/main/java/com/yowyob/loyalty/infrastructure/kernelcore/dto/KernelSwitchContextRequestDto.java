package com.yowyob.loyalty.infrastructure.kernelcore.dto;

import java.util.UUID;

/** Corps de POST /api/auth/switch-context ; {@code agencyId} null : toute l'organisation. */
public record KernelSwitchContextRequestDto(UUID tenantId, UUID organizationId, UUID agencyId) {
}
