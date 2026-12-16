package top.egon.cola.tianshi.liesi.infrastructure.persistence;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Repository;
import top.egon.cola.platform.tianquan.auth.starter.datascope.TianquanDataScopeContext;
import top.egon.cola.platform.tianquan.auth.starter.datascope.TianquanDataScopeSqlHelper;
import top.egon.cola.tianshi.liesi.domain.gateway.RewardLogRepository;
import top.egon.cola.tianshi.liesi.domain.model.RewardLog;

import java.sql.PreparedStatement;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

@Repository
@RequiredArgsConstructor
public class JdbcRewardLogRepository implements RewardLogRepository {

    private static final RowMapper<RewardLog> LOG_MAPPER = (rs, rowNum) -> RewardLog.builder()
            .id(rs.getLong("id"))
            .tenantId(rs.getLong("tenant_id"))
            .customerId(rs.getLong("customer_id"))
            .appCode(rs.getString("app_code"))
            .sourceType(rs.getString("source_type"))
            .sourceRef(rs.getString("source_ref"))
            .idempotencyKey(rs.getString("idempotency_key"))
            .rewardPlanCode(rs.getString("reward_plan_code"))
            .rewardDays(rs.getInt("reward_days"))
            .rewardAiCredits(rs.getLong("reward_ai_credits"))
            .fulfillmentStatus(rs.getString("fulfillment_status"))
            .detailMessage(rs.getString("detail_message"))
            .createdAt(JdbcSupport.getInstant(rs, "created_at"))
            .build();

    private final JdbcTemplate jdbcTemplate;

    private record ScopeOwner(Long orgId, Long deptId, String createUserId) {
    }

    @Override
    public Optional<RewardLog> findById(long tenantId, long id) {
        List<RewardLog> rows = jdbcTemplate.query(
                "SELECT * FROM ls_reward_log WHERE tenant_id = ? AND id = ?",
                LOG_MAPPER,
                tenantId,
                id
        );
        if (rows.isEmpty()) {
            return Optional.empty();
        }
        if (TianquanDataScopeContext.currentActionScope() != null || TianquanDataScopeContext.currentQueryScope() != null) {
            ScopeOwner owner = loadScopeOwnerById(id);
            if (owner != null) {
                TianquanDataScopeContext.assertWriteAllowed(owner.orgId(), owner.deptId(), null, owner.createUserId());
            }
        }
        return Optional.of(rows.getFirst());
    }

    @Override
    public Optional<RewardLog> findByIdempotencyKey(String idempotencyKey) {
        List<RewardLog> rows = jdbcTemplate.query(
                "SELECT * FROM ls_reward_log WHERE idempotency_key = ?",
                LOG_MAPPER,
                idempotencyKey
        );
        return rows.stream().findFirst();
    }

    @Override
    public RewardLog insert(RewardLog l) {
        String sql = """
                INSERT INTO ls_reward_log (
                    tenant_id, customer_id, app_code, source_type, source_ref, idempotency_key,
                    reward_plan_code, reward_days, reward_ai_credits, fulfillment_status, detail_message, created_at
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """;
        KeyHolder kh = new GeneratedKeyHolder();
        jdbcTemplate.update(con -> {
            PreparedStatement ps = con.prepareStatement(sql, new String[]{"id"});
            ps.setLong(1, l.getTenantId());
            ps.setLong(2, l.getCustomerId());
            ps.setString(3, l.getAppCode());
            ps.setString(4, l.getSourceType());
            ps.setString(5, l.getSourceRef());
            ps.setString(6, l.getIdempotencyKey());
            ps.setString(7, l.getRewardPlanCode());
            ps.setInt(8, l.getRewardDays());
            ps.setLong(9, l.getRewardAiCredits());
            ps.setString(10, l.getFulfillmentStatus());
            ps.setString(11, l.getDetailMessage());
            ps.setObject(12, JdbcSupport.toOffsetUtc(l.getCreatedAt()));
            return ps;
        }, kh);
        l.setId(JdbcSupport.extractGeneratedId(kh));
        return l;
    }

    @Override
    public void updateFulfillmentStatus(long id, String status, String detailMessage) {
        if (TianquanDataScopeContext.currentActionScope() != null) {
            ScopeOwner owner = loadScopeOwnerById(id);
            if (owner != null) {
                TianquanDataScopeContext.assertWriteAllowed(owner.orgId(), owner.deptId(), null, owner.createUserId());
            }
        }
        String msg = detailMessage == null ? "" : detailMessage;
        if (msg.length() > 250) {
            msg = msg.substring(0, 250);
        }
        jdbcTemplate.update(
                "UPDATE ls_reward_log SET fulfillment_status = ?, detail_message = ? WHERE id = ?",
                status,
                msg,
                id
        );
    }

    @Override
    public List<RewardLog> findAllByTenant(long tenantId) {
        StringBuilder sql = new StringBuilder("SELECT * FROM ls_reward_log WHERE tenant_id = ?");
        List<Object> params = new ArrayList<>();
        params.add(tenantId);
        TianquanDataScopeSqlHelper.appendReadPredicate(
                sql, params, TianquanDataScopeSqlHelper.SqlColumns.standard(null)
        );
        sql.append(" ORDER BY id DESC");
        return jdbcTemplate.query(sql.toString(), LOG_MAPPER, params.toArray());
    }

    @Override
    public long countByStatus(long tenantId, String status) {
        StringBuilder sql = new StringBuilder("SELECT COUNT(*) FROM ls_reward_log WHERE tenant_id = ? AND fulfillment_status = ?");
        List<Object> params = new ArrayList<>();
        params.add(tenantId);
        params.add(status);
        TianquanDataScopeSqlHelper.appendReadPredicate(
                sql, params, TianquanDataScopeSqlHelper.SqlColumns.standard(null)
        );
        Long count = jdbcTemplate.queryForObject(sql.toString(), Long.class, params.toArray());
        return count == null ? 0L : count;
    }

    private ScopeOwner loadScopeOwnerById(long id) {
        List<ScopeOwner> rows = jdbcTemplate.query(
                "SELECT org_id, dept_id, create_user_id FROM ls_reward_log WHERE id = ?",
                (rs, rowNum) -> new ScopeOwner(rs.getLong("org_id"), rs.getLong("dept_id"), rs.getString("create_user_id")),
                id
        );
        return rows.isEmpty() ? null : rows.getFirst();
    }
}
