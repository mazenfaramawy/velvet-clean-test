package com.werkhaus.velvet.common.error;

import java.util.Map;

/**
 * A rejection caused by one of the numbered business rules (BR-xx). These are logged once,
 * with their code, by {@code BusinessRuleRejectionAspect} so they can be analysed later.
 */
public class BusinessRuleException extends ApiException {

    private volatile boolean logged;

    public BusinessRuleException(ErrorCode rule) {
        this(rule, rule.defaultMessage(), Map.of());
    }

    public BusinessRuleException(ErrorCode rule, String message) {
        this(rule, message, Map.of());
    }

    public BusinessRuleException(ErrorCode rule, String message, Map<String, Object> details) {
        super(requireRule(rule), message, details);
    }

    private static ErrorCode requireRule(ErrorCode code) {
        if (!code.isBusinessRule()) {
            throw new IllegalArgumentException(code + " is not a business rule code");
        }
        return code;
    }

    /** @return true the first time it is called, so a rejection is logged once even when rethrown. */
    public boolean markLogged() {
        if (logged) {
            return false;
        }
        logged = true;
        return true;
    }
}
