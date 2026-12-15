package top.egon.cola.tianshi.liesi.facade.dto.app;

import java.time.Instant;

public record RedeemCodeResultDTO(
        String code,
        String batchCode,
        String title,
        String rewardPlanCode,
        int rewardDays,
        long rewardAiCredits,
        String fulfillmentStatus,
        Instant redeemedAt
) {
}
