package top.egon.cola.tianshi.liesi.facade.dto.app;

import java.time.Instant;

public record CampaignClaimResultDTO(
        String campaignCode,
        String campaignName,
        String rewardPlanCode,
        int rewardDays,
        long rewardAiCredits,
        String fulfillmentStatus,
        Instant claimedAt
) {
}
