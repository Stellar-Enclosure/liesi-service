package top.egon.cola.tianshi.liesi.facade.dto.app;

import java.time.Instant;

public record AppCampaignDTO(
        long id,
        String appCode,
        String campaignCode,
        String name,
        String description,
        String campaignType,
        boolean eduRequired,
        String rewardPlanCode,
        int rewardDays,
        long rewardAiCredits,
        int maxClaims,
        int claimedCount,
        Instant startAt,
        Instant endAt,
        String status,
        boolean claimedByMe,
        boolean eligible
) {
}
