package top.egon.cola.tianshi.liesi.domain.gateway;

import top.egon.cola.tianshi.liesi.domain.model.RedeemBatch;
import top.egon.cola.tianshi.liesi.domain.model.RedeemCode;
import top.egon.cola.tianshi.liesi.domain.model.RedeemRecord;

import java.util.List;
import java.util.Optional;

public interface RedeemRepository {

    List<RedeemBatch> findAllBatches(long tenantId);

    Optional<RedeemBatch> findBatchById(long tenantId, long batchId);

    Optional<RedeemBatch> findBatchByCode(String batchCode);

    RedeemBatch insertBatch(RedeemBatch batch);

    boolean updateBatchStatus(long tenantId, long batchId, String status);

    void insertCodes(List<RedeemCode> codes);

    List<RedeemCode> findCodesByBatch(long tenantId, long batchId);

    Optional<RedeemCode> findCodeByValue(long tenantId, String normalizedCode);

    boolean existsCodeValue(String normalizedCode);

    Optional<RedeemRecord> findRecordByCustomerAndCodeId(long tenantId, long codeId, long customerId);

    boolean tryIncrementCodeAndBatchUsage(long tenantId, long codeId, long batchId);

    RedeemRecord insertRecord(RedeemRecord record);

    long countBatches(long tenantId);

    long countRedeemedRecords(long tenantId);
}
