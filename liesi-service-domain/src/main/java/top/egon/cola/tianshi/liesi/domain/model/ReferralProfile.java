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
public class ReferralProfile {
    private Long id;
    private long tenantId;
    private long customerId;
    private String appCode;
    private String inviteCode;
    private int invitedCount;
    private int qualifiedCount;
    private Instant createdAt;
}
