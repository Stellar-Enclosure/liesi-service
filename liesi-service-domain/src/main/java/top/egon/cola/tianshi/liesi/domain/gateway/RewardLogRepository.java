package top.egon.cola.tianshi.liesi.domain.gateway;

import top.egon.cola.tianshi.liesi.domain.model.RewardLog;

import java.util.List;
import java.util.Optional;

public interface RewardLogRepository {

    Optional<RewardLog> findById(long tenantId, long id);

    Optional<RewardLog> findByIdempotencyKey(String idempotencyKey);

    RewardLog insert(RewardLog log);

    void updateFulfillmentStatus(long id, String status, String detailMessage);

    List<RewardLog> findAllByTenant(long tenantId);

    long countByStatus(long tenantId, String status);
}
