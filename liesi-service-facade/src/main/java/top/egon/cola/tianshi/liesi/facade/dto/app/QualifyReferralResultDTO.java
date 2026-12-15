package top.egon.cola.tianshi.liesi.facade.dto.app;

import java.time.Instant;

public record QualifyReferralResultDTO(
        String inviteCode,
        long inviterCustomerId,
        String status,
        String inviterRewardPlanCode,
        int inviterRewardDays,
        long inviterRewardAiCredits,
        String fulfillmentStatus,
        Instant qualifiedAt
) {
}
