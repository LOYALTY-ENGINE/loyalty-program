package com.yowyob.loyalty.infrastructure.persistence.promo.repository;

import com.yowyob.loyalty.infrastructure.persistence.promo.entity.PromoCampaignEntity;
import org.springframework.data.r2dbc.repository.Query;
import org.springframework.data.r2dbc.repository.R2dbcRepository;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.util.UUID;

public interface PromoCampaignR2dbcRepository extends R2dbcRepository<PromoCampaignEntity, UUID> {
    Mono<PromoCampaignEntity> findByIdAndTenantId(UUID id, UUID tenantId);
    Mono<PromoCampaignEntity> findByTenantIdAndCode(UUID tenantId, String code);
    @Query("SELECT * FROM promo_campaigns WHERE tenant_id = :tenantId AND code = :code AND scope_type = :scopeType AND COALESCE(scope_id, '') = COALESCE(:scopeId, '') LIMIT 1")
    Mono<PromoCampaignEntity> findByTenantIdAndCodeAndScope(UUID tenantId, String code, String scopeType, String scopeId);
    Flux<PromoCampaignEntity> findAllByTenantId(UUID tenantId);
    @Query("SELECT * FROM promo_campaigns WHERE tenant_id = :tenantId AND scope_type = :scopeType AND COALESCE(scope_id, '') = COALESCE(:scopeId, '')")
    Flux<PromoCampaignEntity> findAllByTenantIdAndScope(UUID tenantId, String scopeType, String scopeId);
    Flux<PromoCampaignEntity> findAllByTenantIdAndActive(UUID tenantId, boolean active);
    @Query("SELECT * FROM promo_campaigns WHERE tenant_id = :tenantId AND active = :active AND scope_type = :scopeType AND COALESCE(scope_id, '') = COALESCE(:scopeId, '')")
    Flux<PromoCampaignEntity> findAllByTenantIdAndActiveAndScope(UUID tenantId, boolean active, String scopeType, String scopeId);
    Mono<Void> deleteByIdAndTenantId(UUID id, UUID tenantId);
}
