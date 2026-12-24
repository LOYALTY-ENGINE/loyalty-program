package com.yowyob.loyalty.shared.exception;

/** Le noyau refuse l'organisation ou l'agence demandée : pas de place, agence fermée, service non souscrit. */
public class ContextNotAvailableException extends AppException {
    public ContextNotAvailableException(String detail) {
        super(ErrorCode.CONTEXT_NOT_AVAILABLE, detail);
    }
}
