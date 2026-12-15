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
public class RewardLog {
    private Long id;
    private long tenantId;
    private long customerId;
    private String appCode;
    private String sourceType;
    private String sourceRef;
    private String idempotencyKey;
    private String rewardPlanCode;
    private int rewardDays;
    private long rewardAiCredits;
    private String fulfillmentStatus;
    private String detailMessage;
    private Instant createdAt;
}
