package com.yowyob.loyalty.api.auth.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.yowyob.loyalty.application.auth.WorkContextService;

/**
 * @param mfaRequired le changement passe par Yowyob One ID, qui demandera le second facteur
 *                    (prompt=select_account) ; {@code session} est alors absente
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record SwitchContextResponse(boolean mfaRequired, LoginResponse session) {

    public SwitchContextResponse(WorkContextService.SwitchResult result) {
        this(result.mfaRequired(), result.mfaRequired() ? null : new LoginResponse(result.session()));
    }
}
