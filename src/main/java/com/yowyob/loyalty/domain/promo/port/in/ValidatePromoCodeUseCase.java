package com.yowyob.loyalty.domain.promo.port.in;

import com.yowyob.loyalty.domain.promo.model.PromoScope;
import com.yowyob.loyalty.domain.promo.model.PromoValidationResult;
import com.yowyob.loyalty.domain.shared.model.TenantId;
import com.yowyob.loyalty.domain.shared.model.UserId;
import reactor.core.publisher.Mono;

import java.math.BigDecimal;
import java.util.List;

public interface ValidatePromoCodeUseCase {
    default Mono<PromoValidationResult> validate(TenantId tenantId, String code, UserId memberId, BigDecimal orderAmount) {
        return validate(tenantId, code, memberId, orderAmount, List.of(PromoScope.tenant()));
    }

    Mono<PromoValidationResult> validate(TenantId tenantId, String code, UserId memberId,
                                         BigDecimal orderAmount, List<PromoScope> scopes);
}
