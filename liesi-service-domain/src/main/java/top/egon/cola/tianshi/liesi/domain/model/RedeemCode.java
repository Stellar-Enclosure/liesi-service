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
public class RedeemCode {
    private Long id;
    private long tenantId;
    private long batchId;
    private String code;
    private int maxUses;
    private int usedCount;
    private String status;
    private Instant createdAt;
}
