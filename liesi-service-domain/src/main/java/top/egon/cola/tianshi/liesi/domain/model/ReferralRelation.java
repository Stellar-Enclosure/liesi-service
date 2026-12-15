package top.egon.cola.tianshi.liesi.domain.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ReferralRelation {
    private Long id;
    private long tenantId;
    private String appCode;
    private long inviterCustomerId;
    private long inviteeCustomerId;
    private String inviteCode;
    private String inviteeDeviceId;
    private String status;
    private Instant boundAt;
    private Instant qualifiedAt;
}
