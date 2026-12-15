package top.egon.cola.tianshi.liesi.facade.dto.app;

import jakarta.validation.constraints.NotBlank;

public record BindReferralRequest(
        @NotBlank String inviteCode,
        String appCode
) {
}
