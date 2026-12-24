package com.yowyob.loyalty.infrastructure.kernelcore.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Component
@ConfigurationProperties(prefix = "app.kernel-core")
public class KernelCoreProperties {

    private String baseUrl = "http://localhost:8090";
    private String serviceClientId;
    private String serviceClientSecret;
    private String tokenEndpoint;
    private int connectTimeoutMs = 3000;
    private int readTimeoutMs = 5000;
    /** Tenant plateforme KernelCore (X-Tenant-Id) des ordres de paiement. */
    private String tenantId;
    private Payments payments = new Payments();
    private Sso sso = new Sso();

    public String resolvedTokenEndpoint() {
        if (tokenEndpoint != null && !tokenEndpoint.isBlank()) {
            return tokenEndpoint;
        }
        String base = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
        return base + "/oauth2/token";
    }

    public boolean hasTokenEndpoint() {
        return tokenEndpoint != null && !tokenEndpoint.isBlank();
    }

    public String getBaseUrl() { return baseUrl; }
    public void setBaseUrl(String baseUrl) { this.baseUrl = baseUrl; }

    public String getServiceClientId() { return serviceClientId; }
    public void setServiceClientId(String serviceClientId) { this.serviceClientId = serviceClientId; }

    public String getServiceClientSecret() { return serviceClientSecret; }
    public void setServiceClientSecret(String serviceClientSecret) { this.serviceClientSecret = serviceClientSecret; }

    public String getTokenEndpoint() { return tokenEndpoint; }
    public void setTokenEndpoint(String tokenEndpoint) { this.tokenEndpoint = tokenEndpoint; }

    public int getConnectTimeoutMs() { return connectTimeoutMs; }
    public void setConnectTimeoutMs(int connectTimeoutMs) { this.connectTimeoutMs = connectTimeoutMs; }

    public int getReadTimeoutMs() { return readTimeoutMs; }
    public void setReadTimeoutMs(int readTimeoutMs) { this.readTimeoutMs = readTimeoutMs; }

    public String getTenantId() { return tenantId; }
    public void setTenantId(String tenantId) { this.tenantId = tenantId; }


    public Sso getSso() { return sso; }
    public void setSso(Sso sso) { this.sso = sso; }

    public Payments getPayments() { return payments; }
    public void setPayments(Payments payments) { this.payments = payments; }

    /** Caisse Yowyob (/api/payments/checkout-sessions). */
    public static class Payments {

        /** Faux : aucune recharge réelle, le stub prend le relais. */
        private boolean enabled = false;

        /** URL https publique de ce backend, notifiée en fin de paiement. */
        private String callbackUrl;

        /** Page https publique où ramener le payeur ; {memberId} y est remplacé par le membre rechargé. */
        private String returnUrl;

        public boolean isEnabled() { return enabled; }
        public void setEnabled(boolean enabled) { this.enabled = enabled; }

        public String getCallbackUrl() { return callbackUrl; }
        public void setCallbackUrl(String callbackUrl) { this.callbackUrl = callbackUrl; }

        public String getReturnUrl() { return returnUrl; }
        public void setReturnUrl(String returnUrl) { this.returnUrl = returnUrl; }
    }

    /**
     * Connexion SSO par Yowyob One ID (YowAuth) : OAuth 2.0 code d'autorisation + PKCE,
     * voir docs/SSO-CONTRAT.md. Le code est échangé par ce backend, avec la clé de
     * l'application cliente (serviceClientId / serviceClientSecret) qui ne quitte jamais
     * le serveur.
     */
    public static class Sso {

        /** Portail Yowyob One ID, ex. https://auth-dev.yowyob.com (YOWAUTH_URL). */
        private String portalUrl;

        /**
         * Adresse de retour DÉCLARÉE au noyau pour l'application cliente, à l'identique
         * (YOWAUTH_REDIRECT_URI), ex. https://loyalty.yowyob.com/auth/callback.
         */
        private String redirectUri;

        public boolean isConfigured() {
            return portalUrl != null && !portalUrl.isBlank() && redirectUri != null && !redirectUri.isBlank();
        }

        public String getPortalUrl() { return portalUrl; }
        public void setPortalUrl(String portalUrl) { this.portalUrl = portalUrl; }

        public String getRedirectUri() { return redirectUri; }
        public void setRedirectUri(String redirectUri) { this.redirectUri = redirectUri; }
    }
}
