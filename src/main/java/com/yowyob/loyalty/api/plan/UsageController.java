package com.yowyob.loyalty.api.plan;

import com.yowyob.loyalty.api.plan.dto.UsageResponse;
import com.yowyob.loyalty.application.plan.PlanLimitService;
import com.yowyob.loyalty.shared.multitenancy.TenantContextHolder;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Mono;

@RestController
@RequestMapping("/api/v1/usage")
@Tag(name = "Usage", description = "Consommation de l'organisation et limites de son plan")
public class UsageController {

    private final PlanLimitService planLimits;

    public UsageController(PlanLimitService planLimits) {
        this.planLimits = planLimits;
    }

    @GetMapping
    @PreAuthorize("hasRole('TENANT_ADMIN')")
    public Mono<UsageResponse> usage() {
        return TenantContextHolder.getTenantId().flatMap(planLimits::usage).map(UsageResponse::from);
    }
}
