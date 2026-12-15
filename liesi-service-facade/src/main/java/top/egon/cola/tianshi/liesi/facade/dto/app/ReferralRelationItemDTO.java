package top.egon.cola.tianshi.liesi.facade.dto.app;

import java.time.Instant;

public record ReferralRelationItemDTO(
        long id,
        long inviteeCustomerId,
        String status,
        Instant boundAt,
        Instant qualifiedAt
) {
}
