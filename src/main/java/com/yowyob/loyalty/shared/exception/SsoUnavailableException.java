package com.yowyob.loyalty.shared.exception;

/** SSO non configuré sur ce déploiement (YOWAUTH_URL / YOWAUTH_REDIRECT_URI absents). */
public class SsoUnavailableException extends AppException {
    public SsoUnavailableException(String detail) {
        super(ErrorCode.SSO_UNAVAILABLE, detail);
    }
}
