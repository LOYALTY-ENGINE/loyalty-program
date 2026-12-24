package com.yowyob.loyalty.infrastructure.kernelcore.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * Réponse 200 de POST /oauth2/token (grant authorization_code), au format OAuth 2.0 :
 * champs en snake_case, sans enveloppe ApiResponse. Les jetons sont exactement ceux d'une
 * connexion par formulaire ; tenant_id / organization_id / agency_id portent le contexte
 * choisi sur Yowyob One ID (agency_id absent : toute l'organisation).
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record KernelOAuthTokenResponseDto(
        @JsonProperty("access_token") String accessToken,
        @JsonProperty("token_type") String tokenType,
        @JsonProperty("expires_in") Integer expiresIn,
        @JsonProperty("refresh_token") String refreshToken,
        @JsonProperty("refresh_expires_in") Integer refreshExpiresIn,
        @JsonProperty("scope") String scope,
        @JsonProperty("tenant_id") String tenantId,
        @JsonProperty("organization_id") String organizationId,
        @JsonProperty("agency_id") String agencyId,
        @JsonProperty("user_id") String userId
) {
}
