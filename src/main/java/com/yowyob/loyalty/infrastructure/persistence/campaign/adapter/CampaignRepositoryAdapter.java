package com.yowyob.loyalty.infrastructure.persistence.campaign.adapter;

import com.yowyob.loyalty.domain.campaign.model.Campaign;
import com.yowyob.loyalty.domain.campaign.model.CampaignStatus;
import com.yowyob.loyalty.domain.campaign.port.out.CampaignRepository;
import com.yowyob.loyalty.domain.shared.model.TenantId;
import com.yowyob.loyalty.infrastructure.persistence.campaign.entity.CampaignEntity;
import com.yowyob.loyalty.infrastructure.persistence.campaign.mapper.CampaignMapper;
import com.yowyob.loyalty.infrastructure.persistence.campaign.repository.CampaignR2dbcRepository;
import org.springframework.data.r2dbc.core.R2dbcEntityTemplate;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.time.Instant;
import java.util.UUID;

@Component
public class CampaignRepositoryAdapter implements CampaignRepository {

    private final CampaignR2dbcRepository r2dbcRepo;
    private final CampaignMapper mapper;
    private final R2dbcEntityTemplate template;

    public CampaignRepositoryAdapter(CampaignR2dbcRepository r2dbcRepo, CampaignMapper mapper, R2dbcEntityTemplate template) {
        this.r2dbcRepo = r2dbcRepo;
        this.mapper = mapper;
        this.template = template;
    }

    @Override
    public Mono<Campaign> save(Campaign campaign) {
        CampaignEntity entity = mapper.toEntity(campaign);
        return r2dbcRepo.findById(entity.getId())
                .flatMap(existing -> {
                    entity.setVersion(existing.getVersion());
                    return template.update(entity);
                })
                .switchIfEmpty(Mono.defer(() -> template.insert(entity)))
                .map(mapper::toDomain);
    }

    @Override
    public Mono<Campaign> findById(TenantId tenantId, UUID id) {
        return r2dbcRepo.findByIdAndTenantId(id, tenantId.value()).map(mapper::toDomain);
    }

    @Override
    public Flux<Campaign> findAll(TenantId tenantId) {
        return r2dbcRepo.findAllByTenantId(tenantId.value()).map(mapper::toDomain);
    }

    @Override
    public Flux<Campaign> findAllByScope(TenantId tenantId, String scopeType, String scopeId) {
        String normalizedType = (scopeType == null || scopeType.isBlank()) ? "TENANT" : scopeType.trim().toUpperCase();
        String normalizedId = (scopeId == null || scopeId.isBlank() || "TENANT".equals(normalizedType)) ? null : scopeId.trim();
        return r2dbcRepo.findAllByTenantIdAndScope(tenantId.value(), normalizedType, normalizedId)
                .map(mapper::toDomain);
    }

    @Override
    public Flux<Campaign> findByStatus(TenantId tenantId, CampaignStatus status) {
        return r2dbcRepo.findAllByTenantIdAndStatus(tenantId.value(), status.name()).map(mapper::toDomain);
    }

    @Override
    public Flux<Campaign> findByStatusAndScope(TenantId tenantId, CampaignStatus status, String scopeType, String scopeId) {
        String normalizedType = (scopeType == null || scopeType.isBlank()) ? "TENANT" : scopeType.trim().toUpperCase();
        String normalizedId = (scopeId == null || scopeId.isBlank() || "TENANT".equals(normalizedType)) ? null : scopeId.trim();
        return r2dbcRepo.findAllByTenantIdAndStatusAndScope(tenantId.value(), status.name(), normalizedType, normalizedId)
                .map(mapper::toDomain);
    }

    @Override
    public Flux<Campaign> findDueForActivation(Instant now) {
        return r2dbcRepo.findDueForActivation(now).map(mapper::toDomain);
    }

    @Override
    public Flux<Campaign> findDueForCompletion(Instant now) {
        return r2dbcRepo.findDueForCompletion(now).map(mapper::toDomain);
    }
}
