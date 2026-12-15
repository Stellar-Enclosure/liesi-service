package top.egon.cola.tianshi.liesi.facade.dto.admin;

import java.time.Instant;

public record AdminRedeemCodeDTO(
        long id,
        long batchId,
        String code,
        int maxUses,
        int usedCount,
        String status,
        Instant createdAt
) {
}
