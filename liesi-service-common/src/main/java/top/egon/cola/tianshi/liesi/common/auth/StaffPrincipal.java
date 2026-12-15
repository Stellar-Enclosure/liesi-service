package top.egon.cola.tianshi.liesi.common.auth;

import java.util.List;

public record StaffPrincipal(
        long tenantId,
        String tenantCode,
        long userId,
        String username,
        boolean superAdmin,
        List<String> roles,
        String jti
) {
}
