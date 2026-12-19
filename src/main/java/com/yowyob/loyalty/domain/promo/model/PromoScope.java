package com.yowyob.loyalty.domain.promo.model;

/**
 * Generic scope identifier for promo campaigns, reusable by any integrating platform
 * (e.g., TENANT/null, ORGANIZER/{id}, EVENT/{id}, VENDOR/{id}, PRODUCT/{sku}).
 */
public record PromoScope(String type, String id) {

    public static final String TENANT_TYPE = "TENANT";

    public static PromoScope tenant() {
        return new PromoScope(TENANT_TYPE, null);
    }

    public static PromoScope of(String type, String id) {
        String normalizedType = (type == null || type.isBlank())
                ? TENANT_TYPE
                : type.trim().toUpperCase();
        String normalizedId = (id == null || id.isBlank() || TENANT_TYPE.equals(normalizedType))
                ? null
                : id.trim();
        return new PromoScope(normalizedType, normalizedId);
    }
}
