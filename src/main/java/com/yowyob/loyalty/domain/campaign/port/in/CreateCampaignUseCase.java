package com.yowyob.loyalty.domain.campaign.port.in;

import com.yowyob.loyalty.domain.campaign.model.Campaign;
import com.yowyob.loyalty.domain.campaign.model.CampaignType;
import com.yowyob.loyalty.domain.shared.model.TenantId;
import reactor.core.publisher.Mono;

import java.math.BigDecimal;
import java.time.Instant;

public interface CreateCampaignUseCase {
    default Mono<Campaign> createCampaign(TenantId tenantId, String name, String description,
                                           CampaignType type, String targetEventType,
                                           BigDecimal bonusMultiplier, long bonusPoints,
                                           Instant startDate, Instant endDate) {
        return createCampaign(tenantId, name, description, type, targetEventType,
                bonusMultiplier, bonusPoints, startDate, endDate, "TENANT", null);
    }

    Mono<Campaign> createCampaign(TenantId tenantId, String name, String description,
                                   CampaignType type, String targetEventType,
                                   BigDecimal bonusMultiplier, long bonusPoints,
                                   Instant startDate, Instant endDate,
                                   String scopeType, String scopeId);
}
