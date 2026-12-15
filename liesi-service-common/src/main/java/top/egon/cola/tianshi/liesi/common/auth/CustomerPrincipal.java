package top.egon.cola.tianshi.liesi.common.auth;

public record CustomerPrincipal(
        long tenantId,
        long customerId,
        String email,
        boolean eduVerified,
        String appCode,
        String channel,
        String deviceId,
        String jti
) {
}
