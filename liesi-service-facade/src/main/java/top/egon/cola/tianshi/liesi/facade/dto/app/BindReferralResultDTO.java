package top.egon.cola.tianshi.liesi.facade.dto.app;

import java.time.Instant;

public record BindReferralResultDTO(
        String inviteCode,
        long inviterCustomerId,
        String status,
        long inviteeRewardAiCredits,
        String fulfillmentStatus,
        Instant boundAt
) {
}
