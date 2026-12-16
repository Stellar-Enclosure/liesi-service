package top.egon.cola.tianshi.liesi.infrastructure.persistence;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Repository;
import top.egon.cola.platform.tianquan.auth.starter.datascope.TianquanDataScopeSqlHelper;
import top.egon.cola.tianshi.liesi.domain.gateway.ReferralRepository;
import top.egon.cola.tianshi.liesi.domain.model.ReferralProfile;
import top.egon.cola.tianshi.liesi.domain.model.ReferralRelation;

import java.sql.PreparedStatement;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

@Repository
@RequiredArgsConstructor
public class JdbcReferralRepository implements ReferralRepository {

    private static final RowMapper<ReferralProfile> PROFILE_MAPPER = (rs, rowNum) -> ReferralProfile.builder()
            .id(rs.getLong("id"))
            .tenantId(rs.getLong("tenant_id"))
            .customerId(rs.getLong("customer_id"))
            .appCode(rs.getString("app_code"))
            .inviteCode(rs.getString("invite_code"))
            .invitedCount(rs.getInt("invited_count"))
            .qualifiedCount(rs.getInt("qualified_count"))
            .createdAt(JdbcSupport.getInstant(rs, "created_at"))
            .build();

    private static final RowMapper<ReferralRelation> RELATION_MAPPER = (rs, rowNum) -> ReferralRelation.builder()
            .id(rs.getLong("id"))
            .tenantId(rs.getLong("tenant_id"))
            .appCode(rs.getString("app_code"))
            .inviterCustomerId(rs.getLong("inviter_customer_id"))
            .inviteeCustomerId(rs.getLong("invitee_customer_id"))
            .inviteCode(rs.getString("invite_code"))
            .inviteeDeviceId(rs.getString("invitee_device_id"))
            .status(rs.getString("status"))
            .boundAt(JdbcSupport.getInstant(rs, "bound_at"))
            .qualifiedAt(JdbcSupport.getInstant(rs, "qualified_at"))
            .build();

    private final JdbcTemplate jdbcTemplate;

    @Override
    public Optional<ReferralProfile> findProfile(long tenantId, long customerId, String appCode) {
        List<ReferralProfile> rows = jdbcTemplate.query(
                "SELECT * FROM ls_referral_profile WHERE tenant_id = ? AND customer_id = ? AND app_code = ?",
                PROFILE_MAPPER,
                tenantId,
                customerId,
                appCode
        );
        return rows.stream().findFirst();
    }

    @Override
    public Optional<ReferralProfile> findProfileByInviteCode(long tenantId, String inviteCode) {
        List<ReferralProfile> rows = jdbcTemplate.query(
                "SELECT * FROM ls_referral_profile WHERE tenant_id = ? AND invite_code = ?",
                PROFILE_MAPPER,
                tenantId,
                inviteCode
        );
        return rows.stream().findFirst();
    }

    @Override
    public boolean existsInviteCode(String inviteCode) {
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM ls_referral_profile WHERE invite_code = ?",
                Integer.class,
                inviteCode
        );
        return count != null && count > 0;
    }

    @Override
    public ReferralProfile insertProfile(ReferralProfile p) {
        String sql = """
                INSERT INTO ls_referral_profile (
                    tenant_id, customer_id, app_code, invite_code, invited_count, qualified_count, created_at
                ) VALUES (?, ?, ?, ?, ?, ?, ?)
                """;
        KeyHolder kh = new GeneratedKeyHolder();
        jdbcTemplate.update(con -> {
            PreparedStatement ps = con.prepareStatement(sql, new String[]{"id"});
            ps.setLong(1, p.getTenantId());
            ps.setLong(2, p.getCustomerId());
            ps.setString(3, p.getAppCode());
            ps.setString(4, p.getInviteCode());
            ps.setInt(5, p.getInvitedCount());
            ps.setInt(6, p.getQualifiedCount());
            ps.setObject(7, JdbcSupport.toOffsetUtc(p.getCreatedAt()));
            return ps;
        }, kh);
        p.setId(JdbcSupport.extractGeneratedId(kh));
        return p;
    }

    @Override
    public void incrementInvitedCount(long tenantId, long customerId, String appCode) {
        jdbcTemplate.update(
                """
                UPDATE ls_referral_profile
                SET invited_count = invited_count + 1
                WHERE tenant_id = ? AND customer_id = ? AND app_code = ?
                """,
                tenantId,
                customerId,
                appCode
        );
    }

    @Override
    public void incrementQualifiedCount(long tenantId, long customerId, String appCode) {
        jdbcTemplate.update(
                """
                UPDATE ls_referral_profile
                SET qualified_count = qualified_count + 1
                WHERE tenant_id = ? AND customer_id = ? AND app_code = ?
                """,
                tenantId,
                customerId,
                appCode
        );
    }

    @Override
    public Optional<ReferralRelation> findRelationByInvitee(long tenantId, String appCode, long inviteeCustomerId) {
        List<ReferralRelation> rows = jdbcTemplate.query(
                "SELECT * FROM ls_referral_relation WHERE tenant_id = ? AND app_code = ? AND invitee_customer_id = ?",
                RELATION_MAPPER,
                tenantId,
                appCode,
                inviteeCustomerId
        );
        return rows.stream().findFirst();
    }

    @Override
    public boolean existsDeviceRelation(long tenantId, String appCode, String deviceId) {
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM ls_referral_relation WHERE tenant_id = ? AND app_code = ? AND invitee_device_id = ?",
                Integer.class,
                tenantId,
                appCode,
                deviceId
        );
        return count != null && count > 0;
    }

    @Override
    public List<ReferralRelation> findRelationsByInviter(long tenantId, String appCode, long inviterCustomerId) {
        return jdbcTemplate.query(
                """
                SELECT * FROM ls_referral_relation
                WHERE tenant_id = ? AND app_code = ? AND inviter_customer_id = ?
                ORDER BY id DESC
                """,
                RELATION_MAPPER,
                tenantId,
                appCode,
                inviterCustomerId
        );
    }

    @Override
    public List<ReferralRelation> findAllRelations(long tenantId) {
        StringBuilder sql = new StringBuilder("SELECT * FROM ls_referral_relation WHERE tenant_id = ?");
        List<Object> params = new ArrayList<>();
        params.add(tenantId);
        TianquanDataScopeSqlHelper.appendReadPredicate(
                sql, params, TianquanDataScopeSqlHelper.SqlColumns.standard(null)
        );
        sql.append(" ORDER BY id DESC");
        return jdbcTemplate.query(sql.toString(), RELATION_MAPPER, params.toArray());
    }

    @Override
    public ReferralRelation insertRelation(ReferralRelation r) {
        String sql = """
                INSERT INTO ls_referral_relation (
                    tenant_id, app_code, inviter_customer_id, invitee_customer_id,
                    invite_code, invitee_device_id, status, bound_at, qualified_at
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                """;
        KeyHolder kh = new GeneratedKeyHolder();
        jdbcTemplate.update(con -> {
            PreparedStatement ps = con.prepareStatement(sql, new String[]{"id"});
            ps.setLong(1, r.getTenantId());
            ps.setString(2, r.getAppCode());
            ps.setLong(3, r.getInviterCustomerId());
            ps.setLong(4, r.getInviteeCustomerId());
            ps.setString(5, r.getInviteCode());
            ps.setString(6, r.getInviteeDeviceId());
            ps.setString(7, r.getStatus());
            ps.setObject(8, JdbcSupport.toOffsetUtc(r.getBoundAt()));
            ps.setObject(9, JdbcSupport.toOffsetUtc(r.getQualifiedAt()));
            return ps;
        }, kh);
        r.setId(JdbcSupport.extractGeneratedId(kh));
        return r;
    }

    @Override
    public boolean markRelationQualified(long tenantId, long relationId, Instant qualifiedAt) {
        int rows = jdbcTemplate.update(
                """
                UPDATE ls_referral_relation
                SET status = 'QUALIFIED', qualified_at = ?
                WHERE tenant_id = ? AND id = ? AND status = 'BOUND'
                """,
                JdbcSupport.toOffsetUtc(qualifiedAt),
                tenantId,
                relationId
        );
        return rows > 0;
    }

    @Override
    public long countRelations(long tenantId) {
        StringBuilder sql = new StringBuilder("SELECT COUNT(*) FROM ls_referral_relation WHERE tenant_id = ?");
        List<Object> params = new ArrayList<>();
        params.add(tenantId);
        TianquanDataScopeSqlHelper.appendReadPredicate(
                sql, params, TianquanDataScopeSqlHelper.SqlColumns.standard(null)
        );
        Long count = jdbcTemplate.queryForObject(sql.toString(), Long.class, params.toArray());
        return count == null ? 0L : count;
    }

    @Override
    public long countQualifiedRelations(long tenantId) {
        StringBuilder sql = new StringBuilder("SELECT COUNT(*) FROM ls_referral_relation WHERE tenant_id = ? AND status = 'QUALIFIED'");
        List<Object> params = new ArrayList<>();
        params.add(tenantId);
        TianquanDataScopeSqlHelper.appendReadPredicate(
                sql, params, TianquanDataScopeSqlHelper.SqlColumns.standard(null)
        );
        Long count = jdbcTemplate.queryForObject(sql.toString(), Long.class, params.toArray());
        return count == null ? 0L : count;
    }
}
