package com.yowyob.loyalty.application.promo.handler;

import com.yowyob.loyalty.application.plan.PlanLimitService;
import com.yowyob.loyalty.domain.plan.model.PlanCounter;
import com.yowyob.loyalty.domain.promo.model.PromoCampaign;
import com.yowyob.loyalty.domain.promo.model.PromoScope;
import com.yowyob.loyalty.domain.promo.port.in.GetPromoCampaignUseCase;
import com.yowyob.loyalty.domain.promo.port.in.ManagePromoCampaignUseCase;
import com.yowyob.loyalty.domain.shared.model.TenantId;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.util.UUID;

@Component
public class GetPromoCampaignHandler {

    private final GetPromoCampaignUseCase getUseCase;
    private final ManagePromoCampaignUseCase manageUseCase;
    private final PlanLimitService planLimits;

    public GetPromoCampaignHandler(GetPromoCampaignUseCase getUseCase, ManagePromoCampaignUseCase manageUseCase,
                                   PlanLimitService planLimits) {
        this.getUseCase = getUseCase;
        this.manageUseCase = manageUseCase;
        this.planLimits = planLimits;
    }

    public Mono<PromoCampaign> getById(TenantId tenantId, UUID campaignId) {
        return getUseCase.getById(tenantId, campaignId);
    }

    public Mono<PromoCampaign> getByCode(TenantId tenantId, String code) {
        return getUseCase.getByCode(tenantId, code);
    }

    public Mono<PromoCampaign> getByCodeAndScope(TenantId tenantId, String code, PromoScope scope) {
        return getUseCase.getByCodeAndScope(tenantId, code, scope);
    }

    public Flux<PromoCampaign> listAll(TenantId tenantId) {
        return getUseCase.listAll(tenantId);
    }

    public Flux<PromoCampaign> listAllByScope(TenantId tenantId, PromoScope scope) {
        return getUseCase.listAllByScope(tenantId, scope);
    }

    public Flux<PromoCampaign> listActive(TenantId tenantId) {
        return getUseCase.listActive(tenantId);
    }

    public Flux<PromoCampaign> listActiveByScope(TenantId tenantId, PromoScope scope) {
        return getUseCase.listActiveByScope(tenantId, scope);
    }

    public Mono<PromoCampaign> activate(TenantId tenantId, UUID campaignId) {
        return planLimits.guard(tenantId, PlanCounter.PROMOS, manageUseCase.activate(tenantId, campaignId));
    }

    public Mono<PromoCampaign> deactivate(TenantId tenantId, UUID campaignId) {
        return manageUseCase.deactivate(tenantId, campaignId);
    }

    public Mono<Void> delete(TenantId tenantId, UUID campaignId) {
        return manageUseCase.delete(tenantId, campaignId);
    }
}
