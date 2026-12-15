package top.egon.cola.tianshi.liesi.facade.dto.admin;

import java.util.List;

public record AdminOverviewDTO(
        long activeCampaigns,
        long totalCampaignClaims,
        long totalRedeemBatches,
        long totalCodesRedeemed,
        long totalReferralsBound,
        long totalReferralsQualified,
        long fulfilledRewardsCount,
        long pendingRetryRewardsCount,
        List<AdminCampaignDTO> launchCampaigns
) {
}
