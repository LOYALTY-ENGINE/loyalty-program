package com.yowyob.loyalty.api.campaign;

import com.yowyob.loyalty.application.plan.PlanLimitService;
import com.yowyob.loyalty.domain.plan.model.PlanCounter;
import com.yowyob.loyalty.api.campaign.dto.request.CreateCampaignRequest;
import com.yowyob.loyalty.api.campaign.dto.response.CampaignResponse;
import com.yowyob.loyalty.domain.campaign.port.in.CreateCampaignUseCase;
import com.yowyob.loyalty.domain.campaign.port.in.GetCampaignUseCase;
import com.yowyob.loyalty.domain.campaign.port.in.ManageCampaignUseCase;
import com.yowyob.loyalty.shared.multitenancy.TenantContextHolder;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/campaigns")
@Tag(name = "Campaigns", description = "Campagnes temporisées et boosts de points")
public class CampaignController {

    private final CreateCampaignUseCase createUseCase;
    private final GetCampaignUseCase getUseCase;
    private final ManageCampaignUseCase manageUseCase;
    private final PlanLimitService planLimits;

    public CampaignController(CreateCampaignUseCase createUseCase,
                               GetCampaignUseCase getUseCase,
                               ManageCampaignUseCase manageUseCase,
                               PlanLimitService planLimits) {
        this.createUseCase = createUseCase;
        this.getUseCase = getUseCase;
        this.manageUseCase = manageUseCase;
        this.planLimits = planLimits;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public Mono<CampaignResponse> create(@Valid @RequestBody CreateCampaignRequest request) {
        return TenantContextHolder.getTenantId()
                .flatMap(tenantId -> planLimits.guard(tenantId, PlanCounter.CAMPAIGNS, Mono.defer(() -> createUseCase.createCampaign(
                        tenantId, request.name(), request.description(),
                        request.campaignType(), request.targetEventType(),
                        request.bonusMultiplier(), request.bonusPoints(),
                        request.startDate(), request.endDate(),
                        request.scopeType(), request.scopeId()))))
                .map(CampaignResponse::from);
    }

    @GetMapping
    public Flux<CampaignResponse> listAll(
            @RequestParam(required = false) String scopeType,
            @RequestParam(required = false) String scopeId) {
        return TenantContextHolder.getTenantId()
                .flatMapMany(tenantId -> (scopeType != null && !scopeType.isBlank())
                        ? getUseCase.listAllByScope(tenantId, scopeType, scopeId)
                        : getUseCase.listAll(tenantId))
                .map(CampaignResponse::from);
    }

    @GetMapping("/active")
    public Flux<CampaignResponse> listActive(
            @RequestParam(required = false) String scopeType,
            @RequestParam(required = false) String scopeId) {
        return TenantContextHolder.getTenantId()
                .flatMapMany(tenantId -> (scopeType != null && !scopeType.isBlank())
                        ? getUseCase.listActiveByScope(tenantId, scopeType, scopeId)
                        : getUseCase.listActive(tenantId))
                .map(CampaignResponse::from);
    }

    @GetMapping("/{campaignId}")
    public Mono<CampaignResponse> getById(@PathVariable UUID campaignId) {
        return TenantContextHolder.getTenantId()
                .flatMap(tenantId -> getUseCase.getById(tenantId, campaignId))
                .map(CampaignResponse::from);
    }

    @PatchMapping("/{campaignId}/activate")
    public Mono<CampaignResponse> activate(@PathVariable UUID campaignId) {
        return TenantContextHolder.getTenantId()
                .flatMap(tenantId -> manageUseCase.activate(tenantId, campaignId))
                .map(CampaignResponse::from);
    }

    @PatchMapping("/{campaignId}/pause")
    public Mono<CampaignResponse> pause(@PathVariable UUID campaignId) {
        return TenantContextHolder.getTenantId()
                .flatMap(tenantId -> manageUseCase.pause(tenantId, campaignId))
                .map(CampaignResponse::from);
    }

    @PatchMapping("/{campaignId}/cancel")
    public Mono<CampaignResponse> cancel(@PathVariable UUID campaignId) {
        return TenantContextHolder.getTenantId()
                .flatMap(tenantId -> manageUseCase.cancel(tenantId, campaignId))
                .map(CampaignResponse::from);
    }
}
