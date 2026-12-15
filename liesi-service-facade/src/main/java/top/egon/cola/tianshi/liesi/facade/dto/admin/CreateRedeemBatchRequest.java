package top.egon.cola.tianshi.liesi.facade.dto.admin;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;

import java.time.Instant;

public record CreateRedeemBatchRequest(
        String appCode,
        @NotBlank String batchCode,
        @NotBlank String titleZh,
        @NotBlank String titleEn,
        @NotBlank String codeMode,
        String rewardPlanCode,
        @Min(0) int rewardDays,
        @Min(0) long rewardAiCredits,
        Integer count,
        Integer totalCodes,
        String promoCode,
        Integer maxUses,
        Integer maxUsesPerCode,
        Instant expiresAt
) {
}
