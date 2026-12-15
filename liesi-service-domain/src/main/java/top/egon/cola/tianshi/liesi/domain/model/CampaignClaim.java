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
public class CampaignClaim {
    private Long id;
    private long tenantId;
    private long campaignId;
    private String campaignCode;
    private long customerId;
    private String idempotencyKey;
    private String fulfillmentStatus;
    private Instant claimedAt;
}
