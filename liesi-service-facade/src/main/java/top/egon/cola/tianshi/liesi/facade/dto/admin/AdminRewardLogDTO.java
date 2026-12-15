package top.egon.cola.tianshi.liesi.facade.dto.admin;

import java.time.Instant;

public record AdminRewardLogDTO(
        long id,
        long tenantId,
        long customerId,
        String appCode,
        String sourceType,
        String sourceRef,
        String idempotencyKey,
        String rewardPlanCode,
        int rewardDays,
        long rewardAiCredits,
        String fulfillmentStatus,
        String detailMessage,
        Instant createdAt
) {
}
