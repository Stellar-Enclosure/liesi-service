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
public class RedeemBatch {
    private Long id;
    private long tenantId;
    private String appCode;
    private String batchCode;
    private String titleZh;
    private String titleEn;
    private String codeMode;
    private String rewardPlanCode;
    private int rewardDays;
    private long rewardAiCredits;
    private int totalCodes;
    private int maxUsesPerCode;
    private int redeemedCount;
    private Instant expiresAt;
    private String status;
    private Instant createdAt;

    public boolean isRedeemableAt(Instant now) {
        if (!"ACTIVE".equalsIgnoreCase(status)) {
            return false;
        }
        return expiresAt == null || !now.isAfter(expiresAt);
    }
}
