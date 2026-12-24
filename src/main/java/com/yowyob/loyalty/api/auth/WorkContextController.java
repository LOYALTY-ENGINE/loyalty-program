package com.yowyob.loyalty.api.auth;

import com.yowyob.loyalty.api.auth.dto.SwitchContextRequest;
import com.yowyob.loyalty.api.auth.dto.SwitchContextResponse;
import com.yowyob.loyalty.application.auth.WorkContextService;
import com.yowyob.loyalty.infrastructure.kernelcore.dto.KernelWorkContextDto;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Mono;

import java.util.List;

/**
 * Hors de /api/v1/auth, dont le client exempte les routes du rafraîchissement automatique :
 * celles-ci sont des appels de session ordinaires, à rejouer après un jeton expiré.
 */
@RestController
@RequestMapping("/api/v1/session/contexts")
@Tag(name = "Session", description = "Organisation et agence de la session du portail")
public class WorkContextController {

    private final WorkContextService workContextService;

    public WorkContextController(WorkContextService workContextService) {
        this.workContextService = workContextService;
    }

    @GetMapping
    @Operation(summary = "Lister mes organisations et agences", description = "eligible=false : l'organisation "
            + "n'ouvre pas cette application, reason dit pourquoi.")
    public Mono<List<KernelWorkContextDto>> list(@RequestHeader(HttpHeaders.AUTHORIZATION) String authorization) {
        return workContextService.list(bearer(authorization));
    }

    @PostMapping("/switch")
    @Operation(summary = "Changer d'organisation ou d'agence", description = "Renvoie de nouveaux jetons, à "
            + "substituer à ceux de la session. 403 si le contexte n'est pas accessible.")
    public Mono<ResponseEntity<SwitchContextResponse>> switchTo(
            @RequestHeader(HttpHeaders.AUTHORIZATION) String authorization,
            @Valid @RequestBody SwitchContextRequest request) {
        return workContextService.switchTo(bearer(authorization), request.tenantId(), request.organizationId(),
                        request.agencyId())
                .map(result -> ResponseEntity.ok()
                        .header(HttpHeaders.CACHE_CONTROL, "no-store")
                        .body(new SwitchContextResponse(result)));
    }

    private static String bearer(String authorizationHeader) {
        return authorizationHeader.replaceFirst("(?i)^Bearer\\s+", "");
    }
}
