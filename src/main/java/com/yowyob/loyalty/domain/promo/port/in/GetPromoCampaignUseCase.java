package com.yowyob.loyalty.domain.promo.port.in;

import com.yowyob.loyalty.domain.promo.model.PromoCampaign;
import com.yowyob.loyalty.domain.promo.model.PromoScope;
import com.yowyob.loyalty.domain.shared.model.TenantId;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.util.UUID;

public interface GetPromoCampaignUseCase {
    Mono<PromoCampaign> getById(TenantId tenantId, UUID campaignId);
    Mono<PromoCampaign> getByCode(TenantId tenantId, String code);
    Mono<PromoCampaign> getByCodeAndScope(TenantId tenantId, String code, PromoScope scope);
    Flux<PromoCampaign> listAll(TenantId tenantId);
    Flux<PromoCampaign> listAllByScope(TenantId tenantId, PromoScope scope);
    Flux<PromoCampaign> listActive(TenantId tenantId);
    Flux<PromoCampaign> listActiveByScope(TenantId tenantId, PromoScope scope);
}
