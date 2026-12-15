package top.egon.cola.tianshi.liesi.common.auth;

import java.util.Set;

public record ServicePrincipal(
        Long tenantId,
        String tenantCode,
        String clientId,
        Set<String> scopes,
        String jti
) {
}
