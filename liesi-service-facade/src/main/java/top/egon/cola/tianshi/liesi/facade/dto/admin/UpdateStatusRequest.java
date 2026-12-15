package top.egon.cola.tianshi.liesi.facade.dto.admin;

import jakarta.validation.constraints.NotBlank;

public record UpdateStatusRequest(
        @NotBlank String status
) {
}
