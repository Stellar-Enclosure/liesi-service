package top.egon.cola.tianshi.liesi.infrastructure.persistence;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Repository;
import top.egon.cola.platform.tianquan.auth.starter.datascope.TianquanDataScopeContext;
import top.egon.cola.platform.tianquan.auth.starter.datascope.TianquanDataScopeSqlHelper;
import top.egon.cola.tianshi.liesi.domain.gateway.CampaignRepository;
import top.egon.cola.tianshi.liesi.domain.model.Campaign;
import top.egon.cola.tianshi.liesi.domain.model.CampaignClaim;

import java.sql.PreparedStatement;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

@Repository
@RequiredArgsConstructor
public class JdbcCampaignRepository implements CampaignRepository {

    private static final RowMapper<Campaign> CAMPAIGN_MAPPER = (rs, rowNum) -> Campaign.builder()
            .id(rs.getLong("id"))
            .tenantId(rs.getLong("tenant_id"))
            .appCode(rs.getString("app_code"))
            .campaignCode(rs.getString("campaign_code"))
            .nameZh(rs.getString("name_zh"))
            .nameEn(rs.getString("name_en"))
            .campaignType(rs.getString("campaign_type"))
            .eduRequired(rs.getBoolean("edu_required"))
            .rewardPlanCode(rs.getString("reward_plan_code"))
            .rewardDays(rs.getInt("reward_days"))
            .rewardAiCredits(rs.getLong("reward_ai_credits"))
            .maxClaims(rs.getInt("max_claims"))
            .claimedCount(rs.getInt("claimed_count"))
            .startAt(JdbcSupport.getInstant(rs, "start_at"))
            .endAt(JdbcSupport.getInstant(rs, "end_at"))
            .status(rs.getString("status"))
            .descriptionZh(rs.getString("description_zh"))
            .descriptionEn(rs.getString("description_en"))
            .createdAt(JdbcSupport.getInstant(rs, "created_at"))
            .updatedAt(JdbcSupport.getInstant(rs, "updated_at"))
            .build();

    private static final RowMapper<CampaignClaim> CLAIM_MAPPER = (rs, rowNum) -> CampaignClaim.builder()
            .id(rs.getLong("id"))
            .tenantId(rs.getLong("tenant_id"))
            .campaignId(rs.getLong("campaign_id"))
            .campaignCode(rs.getString("campaign_code"))
            .customerId(rs.getLong("customer_id"))
            .idempotencyKey(rs.getString("idempotency_key"))
            .fulfillmentStatus(rs.getString("fulfillment_status"))
            .claimedAt(JdbcSupport.getInstant(rs, "claimed_at"))
            .build();

    private final JdbcTemplate jdbcTemplate;

    @Override
    public List<Campaign> findActiveByTenantAndApp(long tenantId, String appCode, Instant now) {
        String sql = """
                SELECT * FROM ls_campaign
                WHERE tenant_id = ?
                  AND app_code = ?
                  AND status = 'ACTIVE'
                  AND start_at <= ?
                  AND (end_at IS NULL OR end_at >= ?)
                ORDER BY id ASC
                """;
        var nowUtc = JdbcSupport.toOffsetUtc(now);
        return jdbcTemplate.query(sql, CAMPAIGN_MAPPER, tenantId, appCode, nowUtc, nowUtc);
    }

    private record ScopeOwner(Long orgId, Long deptId, String createUserId) {
    }

    @Override
    public List<Campaign> findAllByTenant(long tenantId) {
        StringBuilder sql = new StringBuilder("SELECT * FROM ls_campaign WHERE tenant_id = ?");
        List<Object> params = new ArrayList<>();
        params.add(tenantId);
        TianquanDataScopeSqlHelper.appendReadPredicate(
                sql, params, TianquanDataScopeSqlHelper.SqlColumns.standard(null)
        );
        sql.append(" ORDER BY id ASC");
        return jdbcTemplate.query(sql.toString(), CAMPAIGN_MAPPER, params.toArray());
    }

    @Override
    public Optional<Campaign> findById(long tenantId, long id) {
        List<Campaign> rows = jdbcTemplate.query(
                "SELECT * FROM ls_campaign WHERE tenant_id = ? AND id = ?",
                CAMPAIGN_MAPPER,
                tenantId,
                id
        );
        if (rows.isEmpty()) {
            return Optional.empty();
        }
        if (TianquanDataScopeContext.currentQueryScope() != null) {
            ScopeOwner owner = loadScopeOwner(tenantId, id);
            if (owner != null) {
                TianquanDataScopeContext.assertReadAllowed(owner.orgId(), owner.deptId(), null, owner.createUserId());
            }
        }
        return Optional.of(rows.getFirst());
    }

    @Override
    public Optional<Campaign> findByCode(long tenantId, String appCode, String campaignCode) {
        List<Campaign> rows = jdbcTemplate.query(
                "SELECT * FROM ls_campaign WHERE tenant_id = ? AND app_code = ? AND campaign_code = ?",
                CAMPAIGN_MAPPER,
                tenantId,
                appCode,
                campaignCode
        );
        return rows.stream().findFirst();
    }

    @Override
    public Campaign insert(Campaign c) {
        long orgId = TianquanDataScopeContext.currentOrgId();
        long deptId = TianquanDataScopeContext.currentDeptId();
        String createUserId = TianquanDataScopeSqlHelper.currentCreateUserId("");
        String sql = """
                INSERT INTO ls_campaign (
                    tenant_id, app_code, campaign_code, name_zh, name_en, campaign_type,
                    edu_required, reward_plan_code, reward_days, reward_ai_credits,
                    max_claims, claimed_count, start_at, end_at, status,
                    description_zh, description_en, created_at, updated_at,
                    org_id, dept_id, create_user_id
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """;
        KeyHolder kh = new GeneratedKeyHolder();
        jdbcTemplate.update(con -> {
            PreparedStatement ps = con.prepareStatement(sql, new String[]{"id"});
            ps.setLong(1, c.getTenantId());
            ps.setString(2, c.getAppCode());
            ps.setString(3, c.getCampaignCode());
            ps.setString(4, c.getNameZh());
            ps.setString(5, c.getNameEn());
            ps.setString(6, c.getCampaignType());
            ps.setBoolean(7, c.isEduRequired());
            ps.setString(8, c.getRewardPlanCode());
            ps.setInt(9, c.getRewardDays());
            ps.setLong(10, c.getRewardAiCredits());
            ps.setInt(11, c.getMaxClaims());
            ps.setInt(12, c.getClaimedCount());
            ps.setObject(13, JdbcSupport.toOffsetUtc(c.getStartAt()));
            ps.setObject(14, JdbcSupport.toOffsetUtc(c.getEndAt()));
            ps.setString(15, c.getStatus());
            ps.setString(16, c.getDescriptionZh());
            ps.setString(17, c.getDescriptionEn());
            ps.setObject(18, JdbcSupport.toOffsetUtc(c.getCreatedAt()));
            ps.setObject(19, JdbcSupport.toOffsetUtc(c.getUpdatedAt()));
            ps.setLong(20, orgId);
            ps.setLong(21, deptId);
            ps.setString(22, createUserId);
            return ps;
        }, kh);
        c.setId(JdbcSupport.extractGeneratedId(kh));
        return c;
    }

    @Override
    public Campaign update(Campaign c) {
        ScopeOwner owner = loadScopeOwner(c.getTenantId(), c.getId());
        if (owner != null) {
            TianquanDataScopeContext.assertWriteAllowed(owner.orgId(), owner.deptId(), null, owner.createUserId());
        }
        String sql = """
                UPDATE ls_campaign
                SET app_code = ?,
                    campaign_code = ?,
                    name_zh = ?,
                    name_en = ?,
                    campaign_type = ?,
                    edu_required = ?,
                    reward_plan_code = ?,
                    reward_days = ?,
                    reward_ai_credits = ?,
                    max_claims = ?,
                    start_at = ?,
                    end_at = ?,
                    status = ?,
                    description_zh = ?,
                    description_en = ?,
                    updated_at = ?
                WHERE tenant_id = ? AND id = ?
                """;
        jdbcTemplate.update(
                sql,
                c.getAppCode(),
                c.getCampaignCode(),
                c.getNameZh(),
                c.getNameEn(),
                c.getCampaignType(),
                c.isEduRequired(),
                c.getRewardPlanCode(),
                c.getRewardDays(),
                c.getRewardAiCredits(),
                c.getMaxClaims(),
                JdbcSupport.toOffsetUtc(c.getStartAt()),
                JdbcSupport.toOffsetUtc(c.getEndAt()),
                c.getStatus(),
                c.getDescriptionZh(),
                c.getDescriptionEn(),
                JdbcSupport.toOffsetUtc(c.getUpdatedAt()),
                c.getTenantId(),
                c.getId()
        );
        return c;
    }

    @Override
    public boolean updateStatus(long tenantId, long id, String status, Instant updatedAt) {
        ScopeOwner owner = loadScopeOwner(tenantId, id);
        if (owner == null) {
            return false;
        }
        TianquanDataScopeContext.assertWriteAllowed(owner.orgId(), owner.deptId(), null, owner.createUserId());
        int rows = jdbcTemplate.update(
                "UPDATE ls_campaign SET status = ?, updated_at = ? WHERE tenant_id = ? AND id = ?",
                status,
                JdbcSupport.toOffsetUtc(updatedAt),
                tenantId,
                id
        );
        return rows > 0;
    }

    @Override
    public boolean tryIncrementClaimedCount(long tenantId, long campaignId, Instant updatedAt) {
        int rows = jdbcTemplate.update(
                """
                UPDATE ls_campaign
                SET claimed_count = claimed_count + 1, updated_at = ?
                WHERE tenant_id = ? AND id = ? AND status = 'ACTIVE' AND claimed_count < max_claims
                """,
                JdbcSupport.toOffsetUtc(updatedAt),
                tenantId,
                campaignId
        );
        return rows > 0;
    }

    @Override
    public Optional<CampaignClaim> findClaim(long tenantId, long campaignId, long customerId) {
        List<CampaignClaim> rows = jdbcTemplate.query(
                "SELECT * FROM ls_campaign_claim WHERE tenant_id = ? AND campaign_id = ? AND customer_id = ?",
                CLAIM_MAPPER,
                tenantId,
                campaignId,
                customerId
        );
        return rows.stream().findFirst();
    }

    @Override
    public Set<Long> findClaimedCampaignIds(long tenantId, long customerId) {
        List<Long> ids = jdbcTemplate.queryForList(
                "SELECT campaign_id FROM ls_campaign_claim WHERE tenant_id = ? AND customer_id = ?",
                Long.class,
                tenantId,
                customerId
        );
        return new LinkedHashSet<>(ids);
    }

    @Override
    public CampaignClaim insertClaim(CampaignClaim claim) {
        String sql = """
                INSERT INTO ls_campaign_claim (
                    tenant_id, campaign_id, campaign_code, customer_id,
                    idempotency_key, fulfillment_status, claimed_at
                ) VALUES (?, ?, ?, ?, ?, ?, ?)
                """;
        KeyHolder kh = new GeneratedKeyHolder();
        jdbcTemplate.update(con -> {
            PreparedStatement ps = con.prepareStatement(sql, new String[]{"id"});
            ps.setLong(1, claim.getTenantId());
            ps.setLong(2, claim.getCampaignId());
            ps.setString(3, claim.getCampaignCode());
            ps.setLong(4, claim.getCustomerId());
            ps.setString(5, claim.getIdempotencyKey());
            ps.setString(6, claim.getFulfillmentStatus());
            ps.setObject(7, JdbcSupport.toOffsetUtc(claim.getClaimedAt()));
            return ps;
        }, kh);
        claim.setId(JdbcSupport.extractGeneratedId(kh));
        return claim;
    }

    @Override
    public long countActiveCampaigns(long tenantId) {
        StringBuilder sql = new StringBuilder("SELECT COUNT(*) FROM ls_campaign WHERE tenant_id = ? AND status = 'ACTIVE'");
        List<Object> params = new ArrayList<>();
        params.add(tenantId);
        TianquanDataScopeSqlHelper.appendReadPredicate(
                sql, params, TianquanDataScopeSqlHelper.SqlColumns.standard(null)
        );
        Long count = jdbcTemplate.queryForObject(sql.toString(), Long.class, params.toArray());
        return count == null ? 0L : count;
    }

    private ScopeOwner loadScopeOwner(long tenantId, long id) {
        List<ScopeOwner> rows = jdbcTemplate.query(
                "SELECT org_id, dept_id, create_user_id FROM ls_campaign WHERE tenant_id = ? AND id = ?",
                (rs, rowNum) -> new ScopeOwner(rs.getLong("org_id"), rs.getLong("dept_id"), rs.getString("create_user_id")),
                tenantId,
                id
        );
        return rows.isEmpty() ? null : rows.getFirst();
    }

    @Override
    public long countTotalClaims(long tenantId) {
        Long count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM ls_campaign_claim WHERE tenant_id = ?",
                Long.class,
                tenantId
        );
        return count == null ? 0L : count;
    }
}
