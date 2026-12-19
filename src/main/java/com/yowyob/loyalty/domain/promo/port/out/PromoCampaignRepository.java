package com.yowyob.loyalty.domain.promo.port.out;

import com.yowyob.loyalty.domain.promo.model.PromoCampaign;
import com.yowyob.loyalty.domain.promo.model.PromoScope;
import com.yowyob.loyalty.domain.shared.model.TenantId;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.util.List;
import java.util.UUID;

public interface PromoCampaignRepository {
    Mono<PromoCampaign> save(PromoCampaign campaign);
    Mono<PromoCampaign> findById(TenantId tenantId, UUID id);
    Mono<PromoCampaign> findByCode(TenantId tenantId, String code);
    Mono<PromoCampaign> findByCodeAndScope(TenantId tenantId, String code, PromoScope scope);
    Mono<PromoCampaign> findByCodeInScopes(TenantId tenantId, String code, List<PromoScope> scopes);
    Flux<PromoCampaign> findAll(TenantId tenantId);
    Flux<PromoCampaign> findAllByScope(TenantId tenantId, PromoScope scope);
    Flux<PromoCampaign> findActive(TenantId tenantId);
    Flux<PromoCampaign> findActiveByScope(TenantId tenantId, PromoScope scope);
    Mono<Void> deleteById(TenantId tenantId, UUID id);
}
