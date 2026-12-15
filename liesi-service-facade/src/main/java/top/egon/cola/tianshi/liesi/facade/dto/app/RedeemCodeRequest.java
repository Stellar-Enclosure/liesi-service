package top.egon.cola.tianshi.liesi.facade.dto.app;

import jakarta.validation.constraints.NotBlank;

public record RedeemCodeRequest(
        @NotBlank String code,
        String appCode
) {
}
