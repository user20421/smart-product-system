package com.smart.common.security;

public final class InternalServiceSecurity {

    public static final String TOKEN_HEADER = "X-Internal-Token";
    public static final String SERVICE_HEADER = "X-Internal-Service";
    public static final String DEFAULT_TOKEN = "SmartProductInternalLocalSecret2026!ChangeMe";

    private InternalServiceSecurity() {
    }
}
