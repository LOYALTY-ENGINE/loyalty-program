package com.yowyob.loyalty.shared.exception;

/**
 * La connexion SSO n'a pas pu être finalisée : parcours expiré ou falsifié (state), ou code
 * refusé par le noyau (expiré, déjà utilisé, vérificateur PKCE faux…). L'utilisateur doit
 * recommencer depuis le bouton Connexion.
 */
public class SsoLoginFailedException extends AppException {
    public SsoLoginFailedException(String detail) {
        super(ErrorCode.SSO_LOGIN_FAILED, detail);
    }
}
