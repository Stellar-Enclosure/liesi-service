package top.egon.cola.tianshi.liesi.domain.model;

public record RewardGrantCommand(
        long tenantId,
        long customerId,
        String appCode,
        String sourceType,
        String sourceRef,
        String idempotencyKey,
        String rewardPlanCode,
        int rewardDays,
        long rewardAiCredits,
        String note
) {
}
