package top.egon.cola.tianshi.liesi.facade.dto.admin;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;

import java.time.Instant;

public record SaveCampaignRequest(
        String appCode,
        @NotBlank String campaignCode,
        @NotBlank String nameZh,
        @NotBlank String nameEn,
        @NotBlank String campaignType,
        boolean eduRequired,
        String rewardPlanCode,
        @Min(0) int rewardDays,
        @Min(0) long rewardAiCredits,
        @Min(1) Integer maxClaims,
        Instant startAt,
        Instant endAt,
        String status,
        String descriptionZh,
        String descriptionEn
) {
}
