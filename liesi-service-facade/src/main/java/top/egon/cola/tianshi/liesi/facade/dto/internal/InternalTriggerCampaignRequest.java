package top.egon.cola.tianshi.liesi.facade.dto.internal;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;

public record InternalTriggerCampaignRequest(
        @Min(1) long tenantId,
        @Min(1) long customerId,
        String appCode,
        @NotBlank String campaignCode,
        boolean eduVerified
) {
}
