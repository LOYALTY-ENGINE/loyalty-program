package com.yowyob.loyalty.domain.promo.port.in;

import com.yowyob.loyalty.domain.promo.model.PromoScope;
import com.yowyob.loyalty.domain.promo.model.PromoUsage;
import com.yowyob.loyalty.domain.shared.model.TenantId;
import com.yowyob.loyalty.domain.shared.model.UserId;
import reactor.core.publisher.Mono;

import java.math.BigDecimal;
import java.util.List;

public interface ApplyPromoCodeUseCase {
    default Mono<PromoUsage> apply(TenantId tenantId, String code, UserId memberId,
                                   String orderId, BigDecimal orderAmount) {
        return apply(tenantId, code, memberId, orderId, orderAmount, List.of(PromoScope.tenant()));
    }

    Mono<PromoUsage> apply(TenantId tenantId, String code, UserId memberId,
                           String orderId, BigDecimal orderAmount, List<PromoScope> scopes);
}
