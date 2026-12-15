package top.egon.cola.tianshi.liesi.infrastructure.gateway;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import top.egon.cola.platform.tianquan.auth.starter.TianquanAuthProperties;
import top.egon.cola.platform.tianquan.auth.starter.TianquanClientCredentialsClient;
import top.egon.cola.tianshi.liesi.domain.gateway.BoduRewardGateway;
import top.egon.cola.tianshi.liesi.domain.model.RewardFulfillmentOutcome;
import top.egon.cola.tianshi.liesi.domain.model.RewardGrantCommand;
import top.egon.cola.tianshi.liesi.infrastructure.config.LiesiProperties;

import javax.net.ssl.SSLContext;
import javax.net.ssl.TrustManagerFactory;
import java.io.ByteArrayInputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyStore;
import java.security.cert.Certificate;
import java.security.cert.CertificateFactory;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/**
 * Cross-service M2M fulfillment gateway to {@code bodu-service} using {@link TianquanClientCredentialsClient}.
 */
@Slf4j
public class HttpBoduRewardGateway implements BoduRewardGateway {

    private final LiesiProperties.BoduProperties boduProperties;
    private final TianquanClientCredentialsClient credentialsClient;
    private final ObjectMapper objectMapper;
    private final HttpClient httpClient;

    public HttpBoduRewardGateway(
            LiesiProperties.BoduProperties boduProperties,
            TianquanAuthProperties tianquanAuthProperties,
            TianquanClientCredentialsClient credentialsClient,
            ObjectMapper objectMapper
    ) {
        this.boduProperties = Objects.requireNonNull(boduProperties, "boduProperties");
        this.credentialsClient = Objects.requireNonNull(credentialsClient, "credentialsClient");
        this.objectMapper = Objects.requireNonNull(objectMapper, "objectMapper");
        this.httpClient = buildHttpClient(tianquanAuthProperties.getTrustCertPath());
    }

    @Override
    public RewardFulfillmentOutcome fulfillReward(RewardGrantCommand command) {
        String baseUrl = trimTrailingSlash(boduProperties.getInternalBaseUrl());
        boolean hasSubscriptionReward = command.rewardDays() > 0
                && command.rewardPlanCode() != null
                && !command.rewardPlanCode().isBlank();
        boolean hasQuotaReward = command.rewardAiCredits() > 0;

        if (!hasSubscriptionReward && !hasQuotaReward) {
            return RewardFulfillmentOutcome.ok("No-op reward (0 days, 0 credits)");
        }

        try {
            Map<String, String> headers = credentialsClient.buildOutboundHeaders(
                    boduProperties.getAudience(),
                    boduProperties.getScopes(),
                    command.tenantId(),
                    null,
                    null
            );

            if (hasSubscriptionReward) {
                Map<String, Object> subPayload = new LinkedHashMap<>();
                subPayload.put("tenantId", command.tenantId());
                subPayload.put("customerId", command.customerId());
                subPayload.put("appCode", command.appCode());
                subPayload.put("planCode", command.rewardPlanCode().trim());
                subPayload.put("durationDays", command.rewardDays());
                subPayload.put("sourceType", command.sourceType());
                subPayload.put("idempotencyKey", command.idempotencyKey() + ":sub");
                subPayload.put("note", command.note() == null ? "" : command.note());

                postJson(baseUrl + "/api/v1/bodu/internal/subscriptions/grant", headers, subPayload);
            }

            if (hasQuotaReward) {
                Map<String, Object> quotaPayload = new LinkedHashMap<>();
                quotaPayload.put("tenantId", command.tenantId());
                quotaPayload.put("customerId", command.customerId());
                quotaPayload.put("appCode", command.appCode());
                quotaPayload.put("quotaCode", "AI_CREDITS");
                quotaPayload.put("amount", command.rewardAiCredits());
                quotaPayload.put("bucket", "PERMANENT");
                quotaPayload.put("sourceType", command.sourceType());
                quotaPayload.put("idempotencyKey", command.idempotencyKey() + ":quota");
                quotaPayload.put("note", command.note() == null ? "" : command.note());

                postJson(baseUrl + "/api/v1/bodu/internal/quotas/credit", headers, quotaPayload);
            }

            return RewardFulfillmentOutcome.ok("Fulfilled via bodu-service");
        } catch (Exception ex) {
            log.warn("Bodu M2M reward fulfillment deferred to PENDING_RETRY (idempotencyKey={}): {}",
                    command.idempotencyKey(), ex.getMessage());
            return RewardFulfillmentOutcome.pendingRetry(ex.getMessage());
        }
    }

    private void postJson(String url, Map<String, String> headers, Map<String, Object> payload) throws Exception {
        String jsonBody = objectMapper.writeValueAsString(payload);
        HttpRequest.Builder reqBuilder = HttpRequest.newBuilder(URI.create(url))
                .header("Content-Type", "application/json")
                .header("Accept", "application/json")
                .timeout(Duration.ofSeconds(5))
                .POST(HttpRequest.BodyPublishers.ofString(jsonBody, StandardCharsets.UTF_8));
        for (Map.Entry<String, String> entry : headers.entrySet()) {
            reqBuilder.header(entry.getKey(), entry.getValue());
        }

        HttpResponse<String> resp = httpClient.send(
                reqBuilder.build(),
                HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8)
        );
        if (resp.statusCode() < 200 || resp.statusCode() >= 300) {
            throw new IllegalStateException("bodu-service returned HTTP " + resp.statusCode() + " on " + url);
        }
        String respBody = resp.body();
        if (respBody != null && !respBody.isBlank()) {
            JsonNode node = objectMapper.readTree(respBody);
            if (node.has("success") && !node.path("success").asBoolean(true)) {
                throw new IllegalStateException("bodu-service rejected fulfillment: " + node.path("message").asText(""));
            }
        }
    }

    private static String trimTrailingSlash(String raw) {
        if (raw == null || raw.isBlank()) {
            return "http://bodu-service:8080";
        }
        String s = raw.trim();
        while (s.endsWith("/")) {
            s = s.substring(0, s.length() - 1);
        }
        return s;
    }

    private static HttpClient buildHttpClient(String trustCertPath) {
        HttpClient.Builder builder = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5));
        if (trustCertPath != null && !trustCertPath.isBlank()) {
            Path p = Path.of(trustCertPath.trim());
            if (Files.isReadable(p)) {
                try {
                    byte[] pem = Files.readAllBytes(p);
                    CertificateFactory cf = CertificateFactory.getInstance("X.509");
                    KeyStore ks = KeyStore.getInstance(KeyStore.getDefaultType());
                    ks.load(null, null);
                    int idx = 0;
                    for (Certificate cert : cf.generateCertificates(new ByteArrayInputStream(pem))) {
                        ks.setCertificateEntry("bodu-ca-" + (++idx), cert);
                    }
                    TrustManagerFactory tmf = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
                    tmf.init(ks);
                    SSLContext ssl = SSLContext.getInstance("TLS");
                    ssl.init(null, tmf.getTrustManagers(), null);
                    builder.sslContext(ssl);
                } catch (Exception ex) {
                    log.warn("Could not load custom CA bundle at {}: {}", trustCertPath, ex.getMessage());
                }
            }
        }
        return builder.build();
    }
}
