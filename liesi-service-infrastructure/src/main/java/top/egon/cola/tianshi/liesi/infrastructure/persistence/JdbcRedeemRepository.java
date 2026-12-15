package top.egon.cola.tianshi.liesi.infrastructure.persistence;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Repository;
import top.egon.cola.tianshi.liesi.domain.gateway.RedeemRepository;
import top.egon.cola.tianshi.liesi.domain.model.RedeemBatch;
import top.egon.cola.tianshi.liesi.domain.model.RedeemCode;
import top.egon.cola.tianshi.liesi.domain.model.RedeemRecord;

import java.sql.PreparedStatement;
import java.util.List;
import java.util.Optional;

@Repository
@RequiredArgsConstructor
public class JdbcRedeemRepository implements RedeemRepository {

    private static final RowMapper<RedeemBatch> BATCH_MAPPER = (rs, rowNum) -> RedeemBatch.builder()
            .id(rs.getLong("id"))
            .tenantId(rs.getLong("tenant_id"))
            .appCode(rs.getString("app_code"))
            .batchCode(rs.getString("batch_code"))
            .titleZh(rs.getString("title_zh"))
            .titleEn(rs.getString("title_en"))
            .codeMode(rs.getString("code_mode"))
            .rewardPlanCode(rs.getString("reward_plan_code"))
            .rewardDays(rs.getInt("reward_days"))
            .rewardAiCredits(rs.getLong("reward_ai_credits"))
            .totalCodes(rs.getInt("total_codes"))
            .maxUsesPerCode(rs.getInt("max_uses_per_code"))
            .redeemedCount(rs.getInt("redeemed_count"))
            .expiresAt(JdbcSupport.getInstant(rs, "expires_at"))
            .status(rs.getString("status"))
            .createdAt(JdbcSupport.getInstant(rs, "created_at"))
            .build();

    private static final RowMapper<RedeemCode> CODE_MAPPER = (rs, rowNum) -> RedeemCode.builder()
            .id(rs.getLong("id"))
            .tenantId(rs.getLong("tenant_id"))
            .batchId(rs.getLong("batch_id"))
            .code(rs.getString("code"))
            .maxUses(rs.getInt("max_uses"))
            .usedCount(rs.getInt("used_count"))
            .status(rs.getString("status"))
            .createdAt(JdbcSupport.getInstant(rs, "created_at"))
            .build();

    private static final RowMapper<RedeemRecord> RECORD_MAPPER = (rs, rowNum) -> RedeemRecord.builder()
            .id(rs.getLong("id"))
            .tenantId(rs.getLong("tenant_id"))
            .batchId(rs.getLong("batch_id"))
            .codeId(rs.getLong("code_id"))
            .code(rs.getString("code"))
            .customerId(rs.getLong("customer_id"))
            .fulfillmentStatus(rs.getString("fulfillment_status"))
            .redeemedAt(JdbcSupport.getInstant(rs, "redeemed_at"))
            .build();

    private final JdbcTemplate jdbcTemplate;

    @Override
    public List<RedeemBatch> findAllBatches(long tenantId) {
        return jdbcTemplate.query(
                "SELECT * FROM ls_redeem_batch WHERE tenant_id = ? ORDER BY id DESC",
                BATCH_MAPPER,
                tenantId
        );
    }

    @Override
    public Optional<RedeemBatch> findBatchById(long tenantId, long batchId) {
        List<RedeemBatch> rows = jdbcTemplate.query(
                "SELECT * FROM ls_redeem_batch WHERE tenant_id = ? AND id = ?",
                BATCH_MAPPER,
                tenantId,
                batchId
        );
        return rows.stream().findFirst();
    }

    @Override
    public Optional<RedeemBatch> findBatchByCode(String batchCode) {
        List<RedeemBatch> rows = jdbcTemplate.query(
                "SELECT * FROM ls_redeem_batch WHERE batch_code = ?",
                BATCH_MAPPER,
                batchCode
        );
        return rows.stream().findFirst();
    }

    @Override
    public RedeemBatch insertBatch(RedeemBatch b) {
        String sql = """
                INSERT INTO ls_redeem_batch (
                    tenant_id, app_code, batch_code, title_zh, title_en, code_mode,
                    reward_plan_code, reward_days, reward_ai_credits,
                    total_codes, max_uses_per_code, redeemed_count, expires_at, status, created_at
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """;
        KeyHolder kh = new GeneratedKeyHolder();
        jdbcTemplate.update(con -> {
            PreparedStatement ps = con.prepareStatement(sql, new String[]{"id"});
            ps.setLong(1, b.getTenantId());
            ps.setString(2, b.getAppCode());
            ps.setString(3, b.getBatchCode());
            ps.setString(4, b.getTitleZh());
            ps.setString(5, b.getTitleEn());
            ps.setString(6, b.getCodeMode());
            ps.setString(7, b.getRewardPlanCode());
            ps.setInt(8, b.getRewardDays());
            ps.setLong(9, b.getRewardAiCredits());
            ps.setInt(10, b.getTotalCodes());
            ps.setInt(11, b.getMaxUsesPerCode());
            ps.setInt(12, b.getRedeemedCount());
            ps.setObject(13, JdbcSupport.toOffsetUtc(b.getExpiresAt()));
            ps.setString(14, b.getStatus());
            ps.setObject(15, JdbcSupport.toOffsetUtc(b.getCreatedAt()));
            return ps;
        }, kh);
        b.setId(JdbcSupport.extractGeneratedId(kh));
        return b;
    }

    @Override
    public boolean updateBatchStatus(long tenantId, long batchId, String status) {
        int rows = jdbcTemplate.update(
                "UPDATE ls_redeem_batch SET status = ? WHERE tenant_id = ? AND id = ?",
                status,
                tenantId,
                batchId
        );
        return rows > 0;
    }

    @Override
    public void insertCodes(List<RedeemCode> codes) {
        String sql = """
                INSERT INTO ls_redeem_code (
                    tenant_id, batch_id, code, max_uses, used_count, status, created_at
                ) VALUES (?, ?, ?, ?, ?, ?, ?)
                """;
        jdbcTemplate.batchUpdate(sql, codes, 100, (ps, c) -> {
            ps.setLong(1, c.getTenantId());
            ps.setLong(2, c.getBatchId());
            ps.setString(3, c.getCode());
            ps.setInt(4, c.getMaxUses());
            ps.setInt(5, c.getUsedCount());
            ps.setString(6, c.getStatus());
            ps.setObject(7, JdbcSupport.toOffsetUtc(c.getCreatedAt()));
        });
    }

    @Override
    public List<RedeemCode> findCodesByBatch(long tenantId, long batchId) {
        return jdbcTemplate.query(
                "SELECT * FROM ls_redeem_code WHERE tenant_id = ? AND batch_id = ? ORDER BY id ASC",
                CODE_MAPPER,
                tenantId,
                batchId
        );
    }

    @Override
    public Optional<RedeemCode> findCodeByValue(long tenantId, String normalizedCode) {
        List<RedeemCode> rows = jdbcTemplate.query(
                "SELECT * FROM ls_redeem_code WHERE tenant_id = ? AND code = ?",
                CODE_MAPPER,
                tenantId,
                normalizedCode
        );
        return rows.stream().findFirst();
    }

    @Override
    public boolean existsCodeValue(String normalizedCode) {
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM ls_redeem_code WHERE code = ?",
                Integer.class,
                normalizedCode
        );
        return count != null && count > 0;
    }

    @Override
    public Optional<RedeemRecord> findRecordByCustomerAndCodeId(long tenantId, long codeId, long customerId) {
        List<RedeemRecord> rows = jdbcTemplate.query(
                "SELECT * FROM ls_redeem_record WHERE tenant_id = ? AND code_id = ? AND customer_id = ?",
                RECORD_MAPPER,
                tenantId,
                codeId,
                customerId
        );
        return rows.stream().findFirst();
    }

    @Override
    public boolean tryIncrementCodeAndBatchUsage(long tenantId, long codeId, long batchId) {
        int codeUpdated = jdbcTemplate.update(
                """
                UPDATE ls_redeem_code
                SET used_count = used_count + 1,
                    status = CASE WHEN used_count + 1 >= max_uses THEN 'EXHAUSTED' ELSE status END
                WHERE tenant_id = ? AND id = ? AND status = 'ACTIVE' AND used_count < max_uses
                """,
                tenantId,
                codeId
        );
        if (codeUpdated <= 0) {
            return false;
        }
        int batchUpdated = jdbcTemplate.update(
                """
                UPDATE ls_redeem_batch
                SET redeemed_count = redeemed_count + 1
                WHERE tenant_id = ? AND id = ? AND status = 'ACTIVE'
                """,
                tenantId,
                batchId
        );
        return batchUpdated > 0;
    }

    @Override
    public RedeemRecord insertRecord(RedeemRecord r) {
        String sql = """
                INSERT INTO ls_redeem_record (
                    tenant_id, batch_id, code_id, code, customer_id, fulfillment_status, redeemed_at
                ) VALUES (?, ?, ?, ?, ?, ?, ?)
                """;
        KeyHolder kh = new GeneratedKeyHolder();
        jdbcTemplate.update(con -> {
            PreparedStatement ps = con.prepareStatement(sql, new String[]{"id"});
            ps.setLong(1, r.getTenantId());
            ps.setLong(2, r.getBatchId());
            ps.setLong(3, r.getCodeId());
            ps.setString(4, r.getCode());
            ps.setLong(5, r.getCustomerId());
            ps.setString(6, r.getFulfillmentStatus());
            ps.setObject(7, JdbcSupport.toOffsetUtc(r.getRedeemedAt()));
            return ps;
        }, kh);
        r.setId(JdbcSupport.extractGeneratedId(kh));
        return r;
    }

    @Override
    public long countBatches(long tenantId) {
        Long count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM ls_redeem_batch WHERE tenant_id = ?",
                Long.class,
                tenantId
        );
        return count == null ? 0L : count;
    }

    @Override
    public long countRedeemedRecords(long tenantId) {
        Long count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM ls_redeem_record WHERE tenant_id = ?",
                Long.class,
                tenantId
        );
        return count == null ? 0L : count;
    }
}
