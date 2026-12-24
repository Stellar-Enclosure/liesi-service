package top.egon.cola.tianshi.liesi.starter;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import top.egon.cola.platform.tianquan.auth.starter.TianquanJwtVerifier;
import top.egon.cola.platform.tianquan.auth.starter.TianquanSessionStore;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class LiesiPlatformIntegrationTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final List<JsonNode> SUBSCRIPTION_GRANTS = new CopyOnWriteArrayList<>();
    private static final List<JsonNode> QUOTA_CREDITS = new CopyOnWriteArrayList<>();
    private static final List<String> TOKEN_REQUEST_BODIES = new CopyOnWriteArrayList<>();
    private static final AtomicBoolean SIMULATE_BODU_OUTAGE = new AtomicBoolean(false);
    private static HttpServer stubServer;

    @DynamicPropertySource
    static void registerDynamicProperties(DynamicPropertyRegistry registry) {
        ensureStubServerStarted();
        String base = "http://127.0.0.1:" + stubServer.getAddress().getPort();
        registry.add("tianquan.auth.token-uri", () -> base + "/oauth2/token");
        registry.add("liesi.bodu.internal-base-url", () -> base);
    }

    @AfterAll
    static void shutdownStubServer() {
        if (stubServer != null) {
            stubServer.stop(0);
            stubServer = null;
        }
    }

    private static synchronized void ensureStubServerStarted() {
        if (stubServer != null) {
            return;
        }
        try {
            stubServer = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            stubServer.createContext("/oauth2/token", exchange -> {
                String form = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
                TOKEN_REQUEST_BODIES.add(form);
                String m2mJwt = LiesiJwtTestSupport.signServiceToken("liesi-service-test", "bodu", "bodu:grant bodu:quota");
                writeJson(exchange, 200, "{\"access_token\":\"" + m2mJwt + "\",\"token_type\":\"Bearer\",\"expires_in\":1800}");
            });
            stubServer.createContext("/api/v1/bodu/internal/subscriptions/grant", exchange -> {
                if (SIMULATE_BODU_OUTAGE.get()) {
                    writeJson(exchange, 503, "{\"success\":false,\"code\":503,\"message\":\"bodu unavailable\"}");
                    return;
                }
                String auth = exchange.getRequestHeaders().getFirst("Authorization");
                if (auth == null || !auth.startsWith("Bearer ")) {
                    writeJson(exchange, 401, "{\"success\":false,\"code\":401}");
                    return;
                }
                JsonNode body = MAPPER.readTree(exchange.getRequestBody().readAllBytes());
                SUBSCRIPTION_GRANTS.add(body);
                writeJson(exchange, 200, "{\"success\":true,\"code\":200,\"data\":{\"granted\":true}}");
            });
            stubServer.createContext("/api/v1/bodu/internal/quotas/credit", exchange -> {
                if (SIMULATE_BODU_OUTAGE.get()) {
                    writeJson(exchange, 503, "{\"success\":false,\"code\":503,\"message\":\"bodu unavailable\"}");
                    return;
                }
                String auth = exchange.getRequestHeaders().getFirst("Authorization");
                if (auth == null || !auth.startsWith("Bearer ")) {
                    writeJson(exchange, 401, "{\"success\":false,\"code\":401}");
                    return;
                }
                JsonNode body = MAPPER.readTree(exchange.getRequestBody().readAllBytes());
                QUOTA_CREDITS.add(body);
                writeJson(exchange, 200, "{\"success\":true,\"code\":200,\"data\":{\"credited\":true}}");
            });
            stubServer.start();
        } catch (IOException ex) {
            throw new IllegalStateException("Failed to start embedded Bodu/Tianquan stub server", ex);
        }
    }

    private static void writeJson(HttpExchange exchange, int status, String json) throws IOException {
        byte[] bytes = json.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json");
        exchange.sendResponseHeaders(status, bytes.length);
        exchange.getResponseBody().write(bytes);
        exchange.close();
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class TestJwksConfiguration {

        @Bean("tianquanJwksKeySource")
        TianquanJwtVerifier.JwksKeySource testTianquanJwksKeySource() {
            return () -> Map.of(LiesiJwtTestSupport.TIANQUAN_KID, LiesiJwtTestSupport.tianquanPublicKey());
        }
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private TianquanSessionStore tianquanSessionStore;

    @BeforeEach
    void resetCaptures() {
        SUBSCRIPTION_GRANTS.clear();
        QUOTA_CREDITS.clear();
        SIMULATE_BODU_OUTAGE.set(false);
    }

    @Test
    void strictThreePlaneAuthIsolationAndAcceptLanguageLocalization() throws Exception {
        String customerJwt = LiesiJwtTestSupport.signCustomerToken(tianquanSessionStore, 
                1L, 1001L, "reader1@example.com", false, "smart-reader", "desktop", "dev-01"
        );
        String staffJwt = LiesiJwtTestSupport.signStaffToken(tianquanSessionStore, 1L, "control", 99L, "ops-admin", true);
        String m2mJwt = LiesiJwtTestSupport.signServiceToken("zongren-service", "liesi", "liesi:trigger");

        // Unauthenticated requests rejected with 401
        mockMvc.perform(get("/api/v1/liesi/app/campaigns"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.code").value(401));

        // ToB Staff JWT rejected on ToC /app/** with 401
        mockMvc.perform(get("/api/v1/liesi/app/campaigns")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + staffJwt))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(401));

        // ToC Customer JWT rejected on /admin/** and /internal/** with 401
        mockMvc.perform(get("/api/v1/liesi/admin/overview")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + customerJwt))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(401));

        mockMvc.perform(post("/api/v1/liesi/internal/campaigns/trigger")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + customerJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"tenantId\":1,\"customerId\":1001,\"campaignCode\":\"SR_WELCOME_2026\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(401));

        // ToB Staff JWT rejected on /internal/**, M2M Service JWT rejected on /admin/**
        mockMvc.perform(post("/api/v1/liesi/internal/campaigns/trigger")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + staffJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"tenantId\":1,\"customerId\":1001,\"campaignCode\":\"SR_WELCOME_2026\"}"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/v1/liesi/admin/overview")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + m2mJwt))
                .andExpect(status().isUnauthorized());

        // Localization check: zh-CN vs en-US on /app/campaigns
        mockMvc.perform(get("/api/v1/liesi/app/campaigns")
                        .param("appCode", "smart-reader")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + customerJwt)
                        .header(HttpHeaders.ACCEPT_LANGUAGE, "zh-CN"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data[0].campaignCode").value("SR_WELCOME_2026"))
                .andExpect(jsonPath("$.data[0].name").value("Smart Reader 首发新客启航礼"))
                .andExpect(jsonPath("$.data[0].eligible").value(true))
                .andExpect(jsonPath("$.data[1].campaignCode").value("SR_EDU_SCHOLAR_2026"))
                .andExpect(jsonPath("$.data[1].eligible").value(false));

        mockMvc.perform(get("/api/v1/liesi/app/campaigns")
                        .param("appCode", "smart-reader")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + customerJwt)
                        .header(HttpHeaders.ACCEPT_LANGUAGE, "en-US"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("OK"))
                .andExpect(jsonPath("$.data[0].name").value("Smart Reader Launch Welcome Pack"))
                .andExpect(jsonPath("$.data[1].name").value("Academic (.edu) Scholar Pioneer Grant"));
    }

    @Test
    void preSeededCampaignsEduEligibilityDuplicateGuardAndBoduFulfillment() throws Exception {
        String nonEduJwt = LiesiJwtTestSupport.signCustomerToken(tianquanSessionStore, 
                1L, 2001L, "user@gmail.com", false, "smart-reader", "desktop", "dev-2001"
        );
        String eduJwt = LiesiJwtTestSupport.signCustomerToken(tianquanSessionStore, 
                1L, 2002L, "researcher@stanford.edu", true, "smart-reader", "desktop", "dev-2002"
        );

        // Non-.edu user rejected with 403 on SR_EDU_SCHOLAR_2026
        mockMvc.perform(post("/api/v1/liesi/app/campaigns/SR_EDU_SCHOLAR_2026/claim")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + nonEduJwt)
                        .header(HttpHeaders.ACCEPT_LANGUAGE, "en-US"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.code").value(403));
        assertThat(SUBSCRIPTION_GRANTS).isEmpty();

        // Non-.edu user claims SR_WELCOME_2026 (7 days PRO_MONTHLY + 200 AI_CREDITS)
        mockMvc.perform(post("/api/v1/liesi/app/campaigns/SR_WELCOME_2026/claim")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + nonEduJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.campaignCode").value("SR_WELCOME_2026"))
                .andExpect(jsonPath("$.data.rewardPlanCode").value("PRO_MONTHLY"))
                .andExpect(jsonPath("$.data.rewardDays").value(7))
                .andExpect(jsonPath("$.data.rewardAiCredits").value(200))
                .andExpect(jsonPath("$.data.fulfillmentStatus").value("FULFILLED"));

        // Verified .edu user claims SR_EDU_SCHOLAR_2026 (30 days SCHOLAR + 500 AI_CREDITS)
        mockMvc.perform(post("/api/v1/liesi/app/campaigns/SR_EDU_SCHOLAR_2026/claim")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + eduJwt)
                        .header(HttpHeaders.ACCEPT_LANGUAGE, "en-US"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.campaignCode").value("SR_EDU_SCHOLAR_2026"))
                .andExpect(jsonPath("$.data.campaignName").value("Academic (.edu) Scholar Pioneer Grant"))
                .andExpect(jsonPath("$.data.rewardPlanCode").value("SCHOLAR"))
                .andExpect(jsonPath("$.data.rewardDays").value(30))
                .andExpect(jsonPath("$.data.rewardAiCredits").value(500))
                .andExpect(jsonPath("$.data.fulfillmentStatus").value("FULFILLED"));

        // Duplicate claim by same .edu user rejected with 409
        mockMvc.perform(post("/api/v1/liesi/app/campaigns/SR_EDU_SCHOLAR_2026/claim")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + eduJwt))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value(409));

        assertThat(SUBSCRIPTION_GRANTS).hasSize(2);
        assertThat(QUOTA_CREDITS).hasSize(2);
        JsonNode eduSub = SUBSCRIPTION_GRANTS.get(1);
        assertThat(eduSub.path("customerId").asLong()).isEqualTo(2002L);
        assertThat(eduSub.path("planCode").asText()).isEqualTo("SCHOLAR");
        assertThat(eduSub.path("durationDays").asInt()).isEqualTo(30);
        assertThat(eduSub.path("idempotencyKey").asText()).endsWith(":sub");

        JsonNode eduQuota = QUOTA_CREDITS.get(1);
        assertThat(eduQuota.path("customerId").asLong()).isEqualTo(2002L);
        assertThat(eduQuota.path("quotaCode").asText()).isEqualTo("AI_CREDITS");
        assertThat(eduQuota.path("amount").asLong()).isEqualTo(500L);
        assertThat(eduQuota.path("bucket").asText()).isEqualTo("PERMANENT");
        assertThat(eduQuota.path("idempotencyKey").asText()).endsWith(":quota");
        assertThat(TOKEN_REQUEST_BODIES).isNotEmpty();
    }

    @Test
    void redeemPreSeededSmartReader2026AndAdminSingleUseBatchFlow() throws Exception {
        String customer1 = LiesiJwtTestSupport.signCustomerToken(tianquanSessionStore, 
                1L, 3001L, "c1@example.com", false, "smart-reader", "desktop", "dev-3001"
        );
        String customer2 = LiesiJwtTestSupport.signCustomerToken(tianquanSessionStore, 
                1L, 3002L, "c2@example.com", false, "smart-reader", "desktop", "dev-3002"
        );
        String staffJwt = LiesiJwtTestSupport.signStaffToken(tianquanSessionStore, 1L, "control", 10L, "marketing-lead", true);

        // Redeem pre-seeded SMARTREADER2026 (input lowercase to verify uppercase normalization)
        mockMvc.perform(post("/api/v1/liesi/app/redeem")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + customer1)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"smartreader2026\",\"appCode\":\"smart-reader\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.code").value("SMARTREADER2026"))
                .andExpect(jsonPath("$.data.rewardPlanCode").value("PRO_MONTHLY"))
                .andExpect(jsonPath("$.data.rewardDays").value(14))
                .andExpect(jsonPath("$.data.rewardAiCredits").value(300))
                .andExpect(jsonPath("$.data.fulfillmentStatus").value("FULFILLED"));

        // Same customer cannot redeem SMARTREADER2026 twice -> 409
        mockMvc.perform(post("/api/v1/liesi/app/redeem")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + customer1)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"SMARTREADER2026\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value(409));

        // Admin generates a SINGLE_USE batch of 10 unique codes
        MvcResult createBatchRes = mockMvc.perform(post("/api/v1/liesi/admin/redeem-batches")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + staffJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "appCode": "smart-reader",
                                  "batchCode": "BATCH_VIP_GIFT_10",
                                  "titleZh": "内测专属一对一激活码",
                                  "titleEn": "Private Beta VIP Single-Use Codes",
                                  "codeMode": "SINGLE_USE",
                                  "rewardPlanCode": "PRO_MONTHLY",
                                  "rewardDays": 30,
                                  "rewardAiCredits": 1000,
                                  "count": 10
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalCodes").value(10))
                .andExpect(jsonPath("$.data.codeMode").value("SINGLE_USE"))
                .andReturn();

        long batchId = MAPPER.readTree(createBatchRes.getResponse().getContentAsString())
                .path("data").path("id").asLong();

        MvcResult codesRes = mockMvc.perform(get("/api/v1/liesi/admin/redeem-batches/" + batchId + "/codes")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + staffJwt))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode codesArray = MAPPER.readTree(codesRes.getResponse().getContentAsString()).path("data");
        assertThat(codesArray.size()).isEqualTo(10);
        String singleCode = codesArray.get(0).path("code").asText();
        assertThat(singleCode).matches("SR-[2-9A-Z]{4}-[2-9A-Z]{4}");

        // Customer 1 redeems the single-use code -> succeeds
        mockMvc.perform(post("/api/v1/liesi/app/redeem")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + customer1)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"" + singleCode + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.rewardDays").value(30))
                .andExpect(jsonPath("$.data.rewardAiCredits").value(1000));

        // Customer 2 tries to redeem the same SINGLE_USE code -> exhausted (409)
        mockMvc.perform(post("/api/v1/liesi/app/redeem")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + customer2)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"" + singleCode + "\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value(409));
    }

    @Test
    void bilateralReferralFlowAndPendingRetryRecovery() throws Exception {
        String inviterJwt = LiesiJwtTestSupport.signCustomerToken(tianquanSessionStore, 
                1L, 4001L, "inviter@example.com", false, "smart-reader", "desktop", "device-A"
        );
        String inviteeJwt = LiesiJwtTestSupport.signCustomerToken(tianquanSessionStore, 
                1L, 4002L, "invitee@example.com", false, "smart-reader", "desktop", "device-B"
        );
        String sameDeviceAbuseJwt = LiesiJwtTestSupport.signCustomerToken(tianquanSessionStore, 
                1L, 4003L, "clone@example.com", false, "smart-reader", "desktop", "device-B"
        );
        String staffJwt = LiesiJwtTestSupport.signStaffToken(tianquanSessionStore, 1L, "control", 10L, "ops-admin", true);

        // 1. Customer A generates deterministic 8-char inviteCode
        MvcResult meRes = mockMvc.perform(get("/api/v1/liesi/app/referrals/me")
                        .param("appCode", "smart-reader")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + inviterJwt))
                .andExpect(status().isOk())
                .andReturn();
        String inviteCode = MAPPER.readTree(meRes.getResponse().getContentAsString())
                .path("data").path("inviteCode").asText();
        assertThat(inviteCode).matches("SR[2-9A-Z]{6}");

        // Self-referral rejected with 400
        mockMvc.perform(post("/api/v1/liesi/app/referrals/bind")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + inviterJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"inviteCode\":\"" + inviteCode + "\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400));

        // 2. Customer B binds inviteCode -> receives +100 permanent AI credits
        mockMvc.perform(post("/api/v1/liesi/app/referrals/bind")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + inviteeJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"inviteCode\":\"" + inviteCode + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.inviterCustomerId").value(4001))
                .andExpect(jsonPath("$.data.status").value("BOUND"))
                .andExpect(jsonPath("$.data.inviteeRewardAiCredits").value(100))
                .andExpect(jsonPath("$.data.fulfillmentStatus").value("FULFILLED"));

        // Anti-abuse: Customer C on same device-B rejected with 400
        mockMvc.perform(post("/api/v1/liesi/app/referrals/bind")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + sameDeviceAbuseJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"inviteCode\":\"" + inviteCode + "\"}"))
                .andExpect(status().isBadRequest());

        // 3. Simulate temporary Bodu outage during qualify -> logged as PENDING_RETRY, then retried via Admin!
        SIMULATE_BODU_OUTAGE.set(true);
        mockMvc.perform(post("/api/v1/liesi/app/referrals/qualify")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + inviteeJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"appCode\":\"smart-reader\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("QUALIFIED"))
                .andExpect(jsonPath("$.data.inviterRewardPlanCode").value("PRO_MONTHLY"))
                .andExpect(jsonPath("$.data.inviterRewardDays").value(7))
                .andExpect(jsonPath("$.data.inviterRewardAiCredits").value(200))
                .andExpect(jsonPath("$.data.fulfillmentStatus").value("PENDING_RETRY"));

        // Verify inviter profile reflects invitedCount=1, qualifiedCount=1
        mockMvc.perform(get("/api/v1/liesi/app/referrals/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + inviterJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.invitedCount").value(1))
                .andExpect(jsonPath("$.data.qualifiedCount").value(1));

        // Restore Bodu availability and retry via Admin endpoint
        SIMULATE_BODU_OUTAGE.set(false);
        MvcResult logsRes = mockMvc.perform(get("/api/v1/liesi/admin/reward-logs")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + staffJwt))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode logs = MAPPER.readTree(logsRes.getResponse().getContentAsString()).path("data");
        long pendingLogId = -1L;
        for (JsonNode item : logs) {
            if ("PENDING_RETRY".equals(item.path("fulfillmentStatus").asText())) {
                pendingLogId = item.path("id").asLong();
                break;
            }
        }
        assertThat(pendingLogId).isPositive();

        mockMvc.perform(post("/api/v1/liesi/admin/reward-logs/" + pendingLogId + "/retry")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + staffJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.fulfillmentStatus").value("FULFILLED"));

        // Admin overview & campaign CRUD sanity check
        mockMvc.perform(get("/api/v1/liesi/admin/overview")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + staffJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.activeCampaigns").value(2))
                .andExpect(jsonPath("$.data.totalReferralsBound").value(1))
                .andExpect(jsonPath("$.data.totalReferralsQualified").value(1));
    }

    @Test
    void adminCampaignCrudPublicPromoBatchAndInternalM2mTrigger() throws Exception {
        String staffJwt = LiesiJwtTestSupport.signStaffToken(tianquanSessionStore, 1L, "control", 10L, "ops-admin", true);
        String m2mJwt = LiesiJwtTestSupport.signServiceToken("zongren-service", "liesi", "liesi:trigger");
        String customerJwt = LiesiJwtTestSupport.signCustomerToken(tianquanSessionStore, 
                1L, 6001L, "promo@example.com", false, "smart-reader", "desktop", "dev-6001"
        );

        MvcResult createRes = mockMvc.perform(post("/api/v1/liesi/admin/campaigns")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + staffJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "appCode": "smart-reader",
                                  "campaignCode": "SR_AUTUMN_FEST_2026",
                                  "nameZh": "金秋研读特惠礼",
                                  "nameEn": "Autumn Reading Festival Pack",
                                  "campaignType": "SEASONAL_PROMO",
                                  "eduRequired": false,
                                  "rewardPlanCode": "PRO_MONTHLY",
                                  "rewardDays": 3,
                                  "rewardAiCredits": 150,
                                  "maxClaims": 5000
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.campaignCode").value("SR_AUTUMN_FEST_2026"))
                .andReturn();

        long createdId = MAPPER.readTree(createRes.getResponse().getContentAsString()).path("data").path("id").asLong();

        mockMvc.perform(put("/api/v1/liesi/admin/campaigns/" + createdId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + staffJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "appCode": "smart-reader",
                                  "campaignCode": "SR_AUTUMN_FEST_2026",
                                  "nameZh": "金秋研读升级礼",
                                  "nameEn": "Autumn Reading Upgraded Pack",
                                  "campaignType": "SEASONAL_PROMO",
                                  "eduRequired": false,
                                  "rewardPlanCode": "PRO_MONTHLY",
                                  "rewardDays": 5,
                                  "rewardAiCredits": 250,
                                  "maxClaims": 5000
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.rewardDays").value(5));

        // Trigger via Internal M2M Plane
        mockMvc.perform(post("/api/v1/liesi/internal/campaigns/trigger")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + m2mJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"tenantId\":1,\"customerId\":6001,\"appCode\":\"smart-reader\",\"campaignCode\":\"SR_AUTUMN_FEST_2026\",\"eduVerified\":false}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.rewardDays").value(5))
                .andExpect(jsonPath("$.data.fulfillmentStatus").value("FULFILLED"));

        // Pause campaign via Admin PATCH
        mockMvc.perform(patch("/api/v1/liesi/admin/campaigns/" + createdId + "/status")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + staffJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"PAUSED\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("PAUSED"));

        // Create custom PUBLIC_PROMO batch and redeem it
        mockMvc.perform(post("/api/v1/liesi/admin/redeem-batches")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + staffJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "appCode": "smart-reader",
                                  "batchCode": "BATCH_AI_CONF_2026",
                                  "titleZh": "AI 学术峰会口令码",
                                  "titleEn": "AI Academic Summit Promo",
                                  "codeMode": "PUBLIC_PROMO",
                                  "rewardPlanCode": "PRO_MONTHLY",
                                  "rewardDays": 10,
                                  "rewardAiCredits": 400,
                                  "promoCode": "AISUMMIT2026",
                                  "maxUses": 200
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.codeMode").value("PUBLIC_PROMO"));

        mockMvc.perform(post("/api/v1/liesi/app/redeem")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + customerJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"aisummit2026\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.code").value("AISUMMIT2026"))
                .andExpect(jsonPath("$.data.rewardDays").value(10));
    }
}
