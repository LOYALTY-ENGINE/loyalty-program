package com.yowyob.loyalty.api.auth.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Paramètres reçus par la page de retour du front ({@code /auth/callback?code=…&state=…}). */
public record SsoCallbackRequest(
        @NotBlank @Size(max = 2048) String code,
        @NotBlank @Size(max = 512) String state
) {
}
