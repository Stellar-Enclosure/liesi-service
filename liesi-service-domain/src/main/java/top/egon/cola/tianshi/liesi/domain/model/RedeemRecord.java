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
public class RedeemRecord {
    private Long id;
    private long tenantId;
    private long batchId;
    private long codeId;
    private String code;
    private long customerId;
    private String fulfillmentStatus;
    private Instant redeemedAt;
}
