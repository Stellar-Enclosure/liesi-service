package top.egon.cola.tianshi.liesi.facade.dto.admin;

import java.time.Instant;

public record AdminCampaignDTO(
        long id,
        long tenantId,
        String appCode,
        String campaignCode,
        String nameZh,
        String nameEn,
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
        String descriptionZh,
        String descriptionEn,
        Instant createdAt,
        Instant updatedAt
) {
}
