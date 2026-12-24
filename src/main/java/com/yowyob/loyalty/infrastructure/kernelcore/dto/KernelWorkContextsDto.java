package com.yowyob.loyalty.infrastructure.kernelcore.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.util.List;

/** Charge utile de GET /api/auth/me/contexts. */
@JsonIgnoreProperties(ignoreUnknown = true)
public record KernelWorkContextsDto(List<KernelWorkContextDto> contexts) {

    public KernelWorkContextsDto {
        contexts = contexts == null ? List.of() : List.copyOf(contexts);
    }
}
