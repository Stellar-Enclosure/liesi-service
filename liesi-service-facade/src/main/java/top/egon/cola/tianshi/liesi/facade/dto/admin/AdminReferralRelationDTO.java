package top.egon.cola.tianshi.liesi.facade.dto.admin;

import java.time.Instant;

public record AdminReferralRelationDTO(
        long id,
        long tenantId,
        String appCode,
        long inviterCustomerId,
        long inviteeCustomerId,
        String inviteCode,
        String inviteeDeviceId,
        String status,
        Instant boundAt,
        Instant qualifiedAt
) {
}
