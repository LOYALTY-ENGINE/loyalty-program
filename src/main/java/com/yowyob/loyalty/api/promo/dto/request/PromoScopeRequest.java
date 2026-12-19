package com.yowyob.loyalty.api.promo.dto.request;

import com.yowyob.loyalty.domain.promo.model.PromoScope;

/**
 * Generic scope reference sent by clients during promo validation/application.
 */
public record PromoScopeRequest(String type, String id) {
    public PromoScope toDomain() {
        return PromoScope.of(type, id);
    }
}
