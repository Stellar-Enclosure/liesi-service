package top.egon.cola.tianshi.liesi.facade.dto.app;

import java.util.List;

public record MyReferralProfileDTO(
        String appCode,
        String inviteCode,
        int invitedCount,
        int qualifiedCount,
        String boundInviterCode,
        String boundStatus,
        List<ReferralRelationItemDTO> relations
) {
}
