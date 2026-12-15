package top.egon.cola.tianshi.liesi.facade.dto.admin;

import java.time.Instant;

public record AdminRedeemBatchDTO(
        long id,
        long tenantId,
        String appCode,
        String batchCode,
        String titleZh,
        String titleEn,
        String codeMode,
        String rewardPlanCode,
        int rewardDays,
        long rewardAiCredits,
        int totalCodes,
        int maxUsesPerCode,
        int redeemedCount,
        Instant expiresAt,
        String status,
        Instant createdAt
) {
}
