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
public class Campaign {
    private Long id;
    private long tenantId;
    private String appCode;
    private String campaignCode;
    private String nameZh;
    private String nameEn;
    private String campaignType;
    private boolean eduRequired;
    private String rewardPlanCode;
    private int rewardDays;
    private long rewardAiCredits;
    private int maxClaims;
    private int claimedCount;
    private Instant startAt;
    private Instant endAt;
    private String status;
    private String descriptionZh;
    private String descriptionEn;
    private Instant createdAt;
    private Instant updatedAt;

    public boolean isActiveAt(Instant now) {
        if (!"ACTIVE".equalsIgnoreCase(status)) {
            return false;
        }
        if (startAt != null && now.isBefore(startAt)) {
            return false;
        }
        return endAt == null || !now.isAfter(endAt);
    }

    public boolean isEligibleFor(boolean customerEduVerified) {
        return !eduRequired || customerEduVerified;
    }
}
