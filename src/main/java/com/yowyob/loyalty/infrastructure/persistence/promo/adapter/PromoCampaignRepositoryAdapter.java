package com.yowyob.loyalty.infrastructure.persistence.promo.adapter;

import com.yowyob.loyalty.domain.promo.model.PromoCampaign;
import com.yowyob.loyalty.domain.promo.model.PromoScope;
import com.yowyob.loyalty.domain.promo.port.out.PromoCampaignRepository;
import com.yowyob.loyalty.domain.shared.model.TenantId;
import com.yowyob.loyalty.infrastructure.persistence.promo.entity.PromoCampaignEntity;
import com.yowyob.loyalty.infrastructure.persistence.promo.mapper.PromoMapper;
import com.yowyob.loyalty.infrastructure.persistence.promo.repository.PromoCampaignR2dbcRepository;
import org.springframework.data.r2dbc.core.R2dbcEntityTemplate;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.util.List;
import java.util.UUID;

@Component
public class PromoCampaignRepositoryAdapter implements PromoCampaignRepository {

    private final PromoCampaignR2dbcRepository r2dbcRepo;
    private final PromoMapper mapper;
    private final R2dbcEntityTemplate template;

    public PromoCampaignRepositoryAdapter(PromoCampaignR2dbcRepository r2dbcRepo, PromoMapper mapper, R2dbcEntityTemplate template) {
        this.r2dbcRepo = r2dbcRepo;
        this.mapper = mapper;
        this.template = template;
    }

    @Override
    public Mono<PromoCampaign> save(PromoCampaign campaign) {
        PromoCampaignEntity entity = mapper.toEntity(campaign);
        return r2dbcRepo.findById(entity.getId())
                .flatMap(existing -> {
                    entity.setVersion(existing.getVersion());
                    return template.update(entity);
                })
                .switchIfEmpty(Mono.defer(() -> template.insert(entity)))
                .map(mapper::toDomain);
    }

    @Override
    public Mono<PromoCampaign> findById(TenantId tenantId, UUID id) {
        return r2dbcRepo.findByIdAndTenantId(id, tenantId.value()).map(mapper::toDomain);
    }

    @Override
    public Mono<PromoCampaign> findByCode(TenantId tenantId, String code) {
        return findByCodeAndScope(tenantId, code, PromoScope.tenant());
    }

    @Override
    public Mono<PromoCampaign> findByCodeAndScope(TenantId tenantId, String code, PromoScope scope) {
        PromoScope normalized = scope != null ? PromoScope.of(scope.type(), scope.id()) : PromoScope.tenant();
        return r2dbcRepo.findByTenantIdAndCodeAndScope(
                        tenantId.value(),
                        code.toUpperCase().trim(),
                        normalized.type(),
                        normalized.id())
                .map(mapper::toDomain);
    }

    @Override
    public Mono<PromoCampaign> findByCodeInScopes(TenantId tenantId, String code, List<PromoScope> scopes) {
        if (scopes == null || scopes.isEmpty()) {
            return findByCode(tenantId, code);
        }
        return Flux.fromIterable(scopes)
                .concatMap(scope -> findByCodeAndScope(tenantId, code, scope))
                .next();
    }

    @Override
    public Flux<PromoCampaign> findAll(TenantId tenantId) {
        return r2dbcRepo.findAllByTenantId(tenantId.value()).map(mapper::toDomain);
    }

    @Override
    public Flux<PromoCampaign> findAllByScope(TenantId tenantId, PromoScope scope) {
        PromoScope normalized = scope != null ? PromoScope.of(scope.type(), scope.id()) : PromoScope.tenant();
        return r2dbcRepo.findAllByTenantIdAndScope(tenantId.value(), normalized.type(), normalized.id())
                .map(mapper::toDomain);
    }

    @Override
    public Flux<PromoCampaign> findActive(TenantId tenantId) {
        return r2dbcRepo.findAllByTenantIdAndActive(tenantId.value(), true).map(mapper::toDomain);
    }

    @Override
    public Flux<PromoCampaign> findActiveByScope(TenantId tenantId, PromoScope scope) {
        PromoScope normalized = scope != null ? PromoScope.of(scope.type(), scope.id()) : PromoScope.tenant();
        return r2dbcRepo.findAllByTenantIdAndActiveAndScope(tenantId.value(), true, normalized.type(), normalized.id())
                .map(mapper::toDomain);
    }

    @Override
    public Mono<Void> deleteById(TenantId tenantId, UUID id) {
        return r2dbcRepo.deleteByIdAndTenantId(id, tenantId.value());
    }
}
