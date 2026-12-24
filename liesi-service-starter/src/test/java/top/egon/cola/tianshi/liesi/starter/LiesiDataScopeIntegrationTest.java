package top.egon.cola.tianshi.liesi.starter;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import top.egon.cola.platform.tianquan.auth.starter.TianquanJwtVerifier;
import top.egon.cola.platform.tianquan.auth.starter.TianquanSessionStore;
import top.egon.cola.platform.tianquan.auth.starter.datascope.TianquanCompiledScopeVO;
import top.egon.cola.platform.tianquan.auth.starter.datascope.TianquanDataScopeProvider;
import top.egon.cola.platform.tianquan.auth.starter.datascope.TianquanMeDataScopeVO;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "tianquan.auth.data-scope.fail-closed=true",
        "spring.datasource.url=jdbc:h2:mem:liesi_datascope_test;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DEFAULT_NULL_ORDERING=HIGH;DB_CLOSE_DELAY=-1"
})
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(LiesiDataScopeIntegrationTest.TestConfig.class)
class LiesiDataScopeIntegrationTest {

    private static final Map<String, TianquanMeDataScopeVO> TOKEN_SCOPES = new ConcurrentHashMap<>();

    @TestConfiguration(proxyBeanMethods = false)
    static class TestConfig {

        @Bean("tianquanJwksKeySource")
        TianquanJwtVerifier.JwksKeySource dsTestTianquanJwksKeySource() {
            return () -> Map.of(LiesiJwtTestSupport.TIANQUAN_KID, LiesiJwtTestSupport.tianquanPublicKey());
        }

        @Bean
        @Primary
        TianquanDataScopeProvider testDataScopeProvider() {
            return (rawBearerToken, appCode) -> Optional.ofNullable(TOKEN_SCOPES.get(rawBearerToken));
        }
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private TianquanSessionStore tianquanSessionStore;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private final ObjectMapper mapper = new ObjectMapper();

    @BeforeEach
    void clearRegistry() {
        TOKEN_SCOPES.clear();
    }

    @Test
    void enforcesDeptAndSubScopeWriteChecksMissingActionFailClosedAndLeavesAppPlaneUntouched() throws Exception {
        // Seed Dept A (101), SubDept A1 (102), and Dept B (201) rows across all 4 scoped tables
        jdbcTemplate.update("""
                INSERT INTO ls_campaign (
                    tenant_id, app_code, campaign_code, name_zh, name_en, campaign_type,
                    edu_required, reward_plan_code, reward_days, reward_ai_credits,
                    max_claims, claimed_count, status, org_id, dept_id, create_user_id
                ) VALUES
                (1, 'smart-reader', 'DS_CAMP_A', '部门A活动', 'Dept A Campaign', 'SEASONAL_PROMO', FALSE, 'PRO_MONTHLY', 7, 100, 1000, 0, 'ACTIVE', 10, 101, 'seed_a'),
                (1, 'smart-reader', 'DS_CAMP_A1', '子部门A1活动', 'SubDept A1 Campaign', 'SEASONAL_PROMO', FALSE, 'PRO_MONTHLY', 7, 100, 1000, 0, 'ACTIVE', 10, 102, 'seed_a1'),
                (1, 'smart-reader', 'DS_CAMP_B', '部门B活动', 'Dept B Campaign', 'SEASONAL_PROMO', FALSE, 'PRO_MONTHLY', 7, 100, 1000, 0, 'ACTIVE', 10, 201, 'seed_b')
                """);
        Long campA1Id = jdbcTemplate.queryForObject("SELECT id FROM ls_campaign WHERE campaign_code = 'DS_CAMP_A1'", Long.class);
        Long campBId = jdbcTemplate.queryForObject("SELECT id FROM ls_campaign WHERE campaign_code = 'DS_CAMP_B'", Long.class);

        jdbcTemplate.update("""
                INSERT INTO ls_redeem_batch (
                    tenant_id, app_code, batch_code, title_zh, title_en, code_mode,
                    reward_plan_code, reward_days, reward_ai_credits, total_codes, max_uses_per_code,
                    redeemed_count, status, org_id, dept_id, create_user_id
                ) VALUES
                (1, 'smart-reader', 'DS_BATCH_A', '部门A批次', 'Dept A Batch', 'PUBLIC_PROMO', 'PRO_MONTHLY', 7, 100, 1, 100, 0, 'ACTIVE', 10, 101, 'seed_a'),
                (1, 'smart-reader', 'DS_BATCH_A1', '子部门A1批次', 'SubDept A1 Batch', 'PUBLIC_PROMO', 'PRO_MONTHLY', 7, 100, 1, 100, 0, 'ACTIVE', 10, 102, 'seed_a1'),
                (1, 'smart-reader', 'DS_BATCH_B', '部门B批次', 'Dept B Batch', 'PUBLIC_PROMO', 'PRO_MONTHLY', 7, 100, 1, 100, 0, 'ACTIVE', 10, 201, 'seed_b')
                """);
        Long batchBId = jdbcTemplate.queryForObject("SELECT id FROM ls_redeem_batch WHERE batch_code = 'DS_BATCH_B'", Long.class);

        jdbcTemplate.update("""
                INSERT INTO ls_referral_relation (
                    tenant_id, app_code, inviter_customer_id, invitee_customer_id, invite_code,
                    invitee_device_id, status, org_id, dept_id, create_user_id
                ) VALUES
                (1, 'smart-reader', 8001, 8011, 'SRDSAAA1', 'dev-ds-a', 'BOUND', 10, 101, 'seed_a'),
                (1, 'smart-reader', 8002, 8012, 'SRDSAAA2', 'dev-ds-a1', 'QUALIFIED', 10, 102, 'seed_a1'),
                (1, 'smart-reader', 8003, 8013, 'SRDSBBB1', 'dev-ds-b', 'BOUND', 10, 201, 'seed_b')
                """);

        jdbcTemplate.update("""
                INSERT INTO ls_reward_log (
                    tenant_id, customer_id, app_code, source_type, source_ref, idempotency_key,
                    reward_plan_code, reward_days, reward_ai_credits, fulfillment_status, detail_message,
                    org_id, dept_id, create_user_id
                ) VALUES
                (1, 8001, 'smart-reader', 'CAMPAIGN', 'DS_CAMP_A', 'ds-rlog-a', 'PRO_MONTHLY', 7, 100, 'FULFILLED', 'ok', 10, 101, 'seed_a'),
                (1, 8002, 'smart-reader', 'CAMPAIGN', 'DS_CAMP_A1', 'ds-rlog-a1', 'PRO_MONTHLY', 7, 100, 'FULFILLED', 'ok', 10, 102, 'seed_a1'),
                (1, 8003, 'smart-reader', 'CAMPAIGN', 'DS_CAMP_B', 'ds-rlog-b', 'PRO_MONTHLY', 7, 100, 'PENDING_RETRY', 'timeout', 10, 201, 'seed_b')
                """);
        Long rlogBId = jdbcTemplate.queryForObject("SELECT id FROM ls_reward_log WHERE idempotency_key = 'ds-rlog-b'", Long.class);

        TianquanCompiledScopeVO deptAndSubA = TianquanCompiledScopeVO.of(
                "DEPT_AND_SUB", false, false, List.of(), List.of(101L, 102L)
        );
        String deptAMgrJwt = LiesiJwtTestSupport.signStaffToken(tianquanSessionStore, 1L, "control", 501L, "liesi_dept_a", false);
        TOKEN_SCOPES.put(deptAMgrJwt, new TianquanMeDataScopeVO(
                1L, "control", false, false, 501L, 501L, "liesi_dept_a", "Dept A Mgr",
                10L, 101L, List.of(), List.of(10L), List.of(101L),
                Set.of("DEPT_MGR"), Set.of("liesi"),
                Set.of("liesi.page.overview", "liesi.page.campaigns", "liesi.page.redeem", "liesi.page.referrals"),
                Set.of("liesi:campaign:write", "liesi:redeem:write"),
                Map.of(
                        "liesi.page.overview", deptAndSubA,
                        "liesi.page.campaigns", deptAndSubA,
                        "liesi.page.redeem", deptAndSubA,
                        "liesi.page.referrals", deptAndSubA
                ),
                Map.of(
                        "liesi:campaign:write", deptAndSubA,
                        "liesi:redeem:write", deptAndSubA
                )
        ));

        String readOnlyJwt = LiesiJwtTestSupport.signStaffToken(tianquanSessionStore, 1L, "control", 502L, "liesi_viewer", false);
        TOKEN_SCOPES.put(readOnlyJwt, new TianquanMeDataScopeVO(
                1L, "control", false, false, 502L, 502L, "liesi_viewer", "Viewer",
                10L, 101L, List.of(), List.of(10L), List.of(101L),
                Set.of("VIEWER"), Set.of("liesi"),
                Set.of("liesi.page.campaigns"),
                Set.of(), // missing liesi:campaign:write and liesi.page.referrals
                Map.of("liesi.page.campaigns", deptAndSubA),
                Map.of()
        ));

        String superAdminJwt = LiesiJwtTestSupport.signStaffToken(tianquanSessionStore, 1L, "control", 1L, "super.admin", true);
        TOKEN_SCOPES.put(superAdminJwt, new TianquanMeDataScopeVO(
                1L, "control", true, false, 1L, 1L, "super.admin", "Super Admin",
                10L, 100L, List.of(), List.of(), List.of(),
                Set.of("SYSTEM_SUPER_ADMIN"), Set.of("liesi"),
                Set.of(), Set.of(), Map.of(), Map.of()
        ));

        // 1. DEPT_AND_SUB sees Dept A + SubDept A1 rows, NOT Dept B across all 4 admin lists
        MvcResult campsRes = mockMvc.perform(get("/api/v1/liesi/admin/campaigns")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + deptAMgrJwt))
                .andExpect(status().isOk())
                .andReturn();
        List<String> visibleCamps = extractField(campsRes, "campaignCode");
        assertThat(visibleCamps).contains("DS_CAMP_A", "DS_CAMP_A1");
        assertThat(visibleCamps).doesNotContain("DS_CAMP_B");

        MvcResult batchesRes = mockMvc.perform(get("/api/v1/liesi/admin/redeem-batches")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + deptAMgrJwt))
                .andExpect(status().isOk())
                .andReturn();
        List<String> visibleBatches = extractField(batchesRes, "batchCode");
        assertThat(visibleBatches).contains("DS_BATCH_A", "DS_BATCH_A1");
        assertThat(visibleBatches).doesNotContain("DS_BATCH_B");

        MvcResult refsRes = mockMvc.perform(get("/api/v1/liesi/admin/referrals")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + deptAMgrJwt))
                .andExpect(status().isOk())
                .andReturn();
        List<String> visibleRefs = extractField(refsRes, "inviteCode");
        assertThat(visibleRefs).contains("SRDSAAA1", "SRDSAAA2");
        assertThat(visibleRefs).doesNotContain("SRDSBBB1");

        MvcResult logsRes = mockMvc.perform(get("/api/v1/liesi/admin/reward-logs")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + deptAMgrJwt))
                .andExpect(status().isOk())
                .andReturn();
        List<String> visibleLogs = extractField(logsRes, "idempotencyKey");
        assertThat(visibleLogs).contains("ds-rlog-a", "ds-rlog-a1");
        assertThat(visibleLogs).doesNotContain("ds-rlog-b");

        // 2. DEPT_AND_SUB editing / mutating / reading Dept B rows -> HTTP 403!
        mockMvc.perform(put("/api/v1/liesi/admin/campaigns/" + campBId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + deptAMgrJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "appCode": "smart-reader",
                                  "campaignCode": "DS_CAMP_B",
                                  "nameZh": "越权修改",
                                  "nameEn": "Forbidden Edit",
                                  "campaignType": "SEASONAL_PROMO",
                                  "eduRequired": false,
                                  "rewardPlanCode": "PRO_MONTHLY",
                                  "rewardDays": 7,
                                  "rewardAiCredits": 100
                                }
                                """))
                .andExpect(status().isForbidden());

        mockMvc.perform(patch("/api/v1/liesi/admin/campaigns/" + campBId + "/status")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + deptAMgrJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"PAUSED\"}"))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/v1/liesi/admin/redeem-batches/" + batchBId + "/codes")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + deptAMgrJwt))
                .andExpect(status().isForbidden());

        mockMvc.perform(patch("/api/v1/liesi/admin/redeem-batches/" + batchBId + "/status")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + deptAMgrJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"PAUSED\"}"))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/v1/liesi/admin/reward-logs/" + rlogBId + "/retry")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + deptAMgrJwt))
                .andExpect(status().isForbidden());

        // 3. DEPT_AND_SUB CAN edit SubDept A1 campaign and create new campaign/batch stamped with (10, 101, liesi_dept_a)
        mockMvc.perform(put("/api/v1/liesi/admin/campaigns/" + campA1Id)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + deptAMgrJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "appCode": "smart-reader",
                                  "campaignCode": "DS_CAMP_A1",
                                  "nameZh": "子部门A1活动-已更新",
                                  "nameEn": "SubDept A1 Updated",
                                  "campaignType": "SEASONAL_PROMO",
                                  "eduRequired": false,
                                  "rewardPlanCode": "PRO_MONTHLY",
                                  "rewardDays": 10,
                                  "rewardAiCredits": 150
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.nameEn").value("SubDept A1 Updated"));

        MvcResult createdCampRes = mockMvc.perform(post("/api/v1/liesi/admin/campaigns")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + deptAMgrJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "appCode": "smart-reader",
                                  "campaignCode": "DS_CAMP_NEW_A",
                                  "nameZh": "部门A新建活动",
                                  "nameEn": "Dept A New Campaign",
                                  "campaignType": "SEASONAL_PROMO",
                                  "eduRequired": false,
                                  "rewardPlanCode": "PRO_MONTHLY",
                                  "rewardDays": 5,
                                  "rewardAiCredits": 100
                                }
                                """))
                .andExpect(status().isOk())
                .andReturn();
        long newCampId = mapper.readTree(createdCampRes.getResponse().getContentAsString(StandardCharsets.UTF_8))
                .path("data").path("id").asLong();
        Map<String, Object> campStamp = jdbcTemplate.queryForMap(
                "SELECT org_id, dept_id, create_user_id FROM ls_campaign WHERE id = ?", newCampId
        );
        assertThat(((Number) campStamp.get("org_id")).longValue()).isEqualTo(10L);
        assertThat(((Number) campStamp.get("dept_id")).longValue()).isEqualTo(101L);
        assertThat(campStamp.get("create_user_id")).isEqualTo("liesi_dept_a");

        MvcResult createdBatchRes = mockMvc.perform(post("/api/v1/liesi/admin/redeem-batches")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + deptAMgrJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "appCode": "smart-reader",
                                  "batchCode": "DS_BATCH_NEW_A",
                                  "titleZh": "部门A新批次",
                                  "titleEn": "Dept A New Batch",
                                  "codeMode": "PUBLIC_PROMO",
                                  "rewardPlanCode": "PRO_MONTHLY",
                                  "rewardDays": 5,
                                  "rewardAiCredits": 100,
                                  "promoCode": "DEPTA2026",
                                  "maxUses": 50
                                }
                                """))
                .andExpect(status().isOk())
                .andReturn();
        long newBatchId = mapper.readTree(createdBatchRes.getResponse().getContentAsString(StandardCharsets.UTF_8))
                .path("data").path("id").asLong();
        Map<String, Object> batchStamp = jdbcTemplate.queryForMap(
                "SELECT org_id, dept_id, create_user_id FROM ls_redeem_batch WHERE id = ?", newBatchId
        );
        assertThat(((Number) batchStamp.get("org_id")).longValue()).isEqualTo(10L);
        assertThat(((Number) batchStamp.get("dept_id")).longValue()).isEqualTo(101L);
        assertThat(batchStamp.get("create_user_id")).isEqualTo("liesi_dept_a");

        // 4. Actor missing action liesi:campaign:write -> HTTP 403 on POST, GET works; missing menu -> 403
        mockMvc.perform(get("/api/v1/liesi/admin/campaigns")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + readOnlyJwt))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/v1/liesi/admin/campaigns")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + readOnlyJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "appCode": "smart-reader",
                                  "campaignCode": "DS_CAMP_DENIED",
                                  "nameZh": "无权创建",
                                  "nameEn": "Denied Campaign",
                                  "campaignType": "SEASONAL_PROMO",
                                  "eduRequired": false,
                                  "rewardPlanCode": "PRO_MONTHLY",
                                  "rewardDays": 3,
                                  "rewardAiCredits": 50
                                }
                                """))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/v1/liesi/admin/referrals")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + readOnlyJwt))
                .andExpect(status().isForbidden());

        // 5. Fail-closed: unresolved staff DataScope -> HTTP 403
        String unresolvedJwt = LiesiJwtTestSupport.signStaffToken(tianquanSessionStore, 1L, "control", 999L, "unknown.staff", false);
        mockMvc.perform(get("/api/v1/liesi/admin/campaigns")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + unresolvedJwt))
                .andExpect(status().isForbidden());

        // 6. superAdmin / ALL sees ALL rows (Dept A, SubDept A1, Dept B, and seeded campaigns)
        MvcResult superRes = mockMvc.perform(get("/api/v1/liesi/admin/campaigns")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + superAdminJwt))
                .andExpect(status().isOk())
                .andReturn();
        List<String> superCamps = extractField(superRes, "campaignCode");
        assertThat(superCamps).contains("SR_WELCOME_2026", "DS_CAMP_A", "DS_CAMP_A1", "DS_CAMP_B", "DS_CAMP_NEW_A");

        // 7. C-end /app/** endpoints remain completely unaffected by ToB Staff DataScope!
        String customerJwt = LiesiJwtTestSupport.signCustomerToken(tianquanSessionStore, 
                1L, 8888L, "toc.liesi@example.com", false, "smart-reader", "desktop", "dev-8888"
        );
        MvcResult appCampsRes = mockMvc.perform(get("/api/v1/liesi/app/campaigns")
                        .param("appCode", "smart-reader")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + customerJwt))
                .andExpect(status().isOk())
                .andReturn();
        List<String> appCamps = extractField(appCampsRes, "campaignCode");
        assertThat(appCamps).contains("SR_WELCOME_2026", "DS_CAMP_A", "DS_CAMP_B");
    }

    private List<String> extractField(MvcResult result, String field) throws Exception {
        JsonNode arr = mapper.readTree(result.getResponse().getContentAsString(StandardCharsets.UTF_8)).path("data");
        List<String> out = new ArrayList<>();
        arr.forEach(n -> out.add(n.path(field).asText()));
        return out;
    }
}
