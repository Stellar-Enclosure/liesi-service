package top.egon.cola.tianshi.liesi.infrastructure.auth;

public interface ZongrenCustomerSessionChecker {

    boolean isSessionActive(
            long tenantId,
            long customerId,
            String channel,
            String deviceId,
            String accessJti,
            long nowEpochSec
    );
}
