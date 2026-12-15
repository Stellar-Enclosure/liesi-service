package top.egon.cola.tianshi.liesi.infrastructure.auth;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.redisson.Redisson;
import org.redisson.api.RMap;
import org.redisson.api.RedissonClient;
import org.redisson.client.codec.StringCodec;
import org.redisson.config.ClusterServersConfig;
import org.redisson.config.Config;
import org.redisson.config.SingleServerConfig;
import top.egon.cola.platform.tianquan.auth.starter.TianquanAuthProperties;

import javax.net.ssl.TrustManagerFactory;
import java.io.ByteArrayInputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyStore;
import java.security.cert.Certificate;
import java.security.cert.CertificateFactory;
import java.time.Instant;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;

/**
 * Checks C-end customer active session in Redis Hash {@code stellar:zr:sess:{tid}:{cid}}
 * when {@code tianquan.auth.redis.enabled=true}.
 */
@Slf4j
public class RedissonZongrenCustomerSessionChecker implements ZongrenCustomerSessionChecker, AutoCloseable {

    private final RedissonClient redisson;
    private final ObjectMapper objectMapper;
    private final String keyPrefix;
    private final boolean ownsClient;

    public RedissonZongrenCustomerSessionChecker(
            RedissonClient redisson,
            ObjectMapper objectMapper,
            String keyPrefix,
            boolean ownsClient
    ) {
        this.redisson = Objects.requireNonNull(redisson, "redisson");
        this.objectMapper = Objects.requireNonNull(objectMapper, "objectMapper");
        this.keyPrefix = (keyPrefix == null || keyPrefix.isBlank()) ? "stellar:zr:sess" : keyPrefix.trim();
        this.ownsClient = ownsClient;
    }

    public static RedissonZongrenCustomerSessionChecker fromRedisProperties(
            TianquanAuthProperties.RedisProperties redis,
            ObjectMapper objectMapper,
            String keyPrefix
    ) {
        Config config = new Config();
        String scheme = redis.isSsl() ? "rediss://" : "redis://";
        String address = scheme + redis.getHost().trim() + ":" + redis.getPort();
        TrustManagerFactory tmf = redis.isSsl() ? loadTrustManagerFactory(redis.getTrustCertPath()) : null;

        if (redis.isCluster()) {
            ClusterServersConfig cluster = config.useClusterServers()
                    .addNodeAddress(address)
                    .setScanInterval(5000)
                    .setMasterConnectionPoolSize(Math.max(2, redis.getPoolSize()))
                    .setMasterConnectionMinimumIdleSize(Math.max(1, redis.getMinIdleSize()))
                    .setSlaveConnectionPoolSize(Math.max(2, redis.getPoolSize()))
                    .setSlaveConnectionMinimumIdleSize(Math.max(1, redis.getMinIdleSize()))
                    .setConnectTimeout(5000)
                    .setTimeout(3000);
            if (redis.getUsername() != null && !redis.getUsername().isBlank()) {
                cluster.setUsername(redis.getUsername().trim());
            }
            if (redis.getPassword() != null && !redis.getPassword().isBlank()) {
                cluster.setPassword(redis.getPassword());
            }
            if (tmf != null) {
                config.setSslTrustManagerFactory(tmf);
            }
        } else {
            SingleServerConfig single = config.useSingleServer()
                    .setAddress(address)
                    .setConnectionPoolSize(Math.max(2, redis.getPoolSize()))
                    .setConnectionMinimumIdleSize(Math.max(1, redis.getMinIdleSize()))
                    .setConnectTimeout(5000)
                    .setTimeout(3000);
            if (redis.getUsername() != null && !redis.getUsername().isBlank()) {
                single.setUsername(redis.getUsername().trim());
            }
            if (redis.getPassword() != null && !redis.getPassword().isBlank()) {
                single.setPassword(redis.getPassword());
            }
            if (tmf != null) {
                config.setSslTrustManagerFactory(tmf);
            }
        }
        return new RedissonZongrenCustomerSessionChecker(Redisson.create(config), objectMapper, keyPrefix, true);
    }

    @Override
    public boolean isSessionActive(
            long tenantId,
            long customerId,
            String channel,
            String deviceId,
            String accessJti,
            long nowEpochSec
    ) {
        if (accessJti == null || accessJti.isBlank()) {
            return false;
        }
        String key = keyPrefix + ":" + tenantId + ":" + customerId;
        RMap<String, String> map = redisson.getMap(key, StringCodec.INSTANCE);

        String ch = channel == null ? "" : channel.trim();
        String did = deviceId == null ? "" : deviceId.trim();
        Set<String> candidateSlots = new LinkedHashSet<>();
        if (!ch.isEmpty() && !did.isEmpty()) {
            candidateSlots.add(ch + ":" + did);
            candidateSlots.add(ch.toLowerCase(Locale.ROOT) + ":" + did);
            candidateSlots.add(ch.toUpperCase(Locale.ROOT) + ":" + did);
        }
        if (!ch.isEmpty()) {
            candidateSlots.add(ch);
            candidateSlots.add(ch.toLowerCase(Locale.ROOT));
        }

        for (String slot : candidateSlots) {
            String raw = map.get(slot);
            if (raw != null && !raw.isBlank() && matchesSlotJson(raw, accessJti, nowEpochSec)) {
                return true;
            }
        }

        Collection<String> allValues = map.readAllValues();
        if (allValues == null || allValues.isEmpty()) {
            return false;
        }
        for (String raw : allValues) {
            if (raw != null && !raw.isBlank() && matchesSlotJson(raw, accessJti, nowEpochSec)) {
                return true;
            }
        }
        return false;
    }

    private boolean matchesSlotJson(String raw, String accessJti, long nowEpochSec) {
        if (accessJti.equals(raw.trim())) {
            return true;
        }
        try {
            JsonNode node = objectMapper.readTree(raw);
            String expStr = firstNonBlankText(node, "refreshExpiresAt", "rtExp", "expiresAt");
            if (!expStr.isBlank()) {
                if (Instant.parse(expStr).getEpochSecond() <= nowEpochSec) {
                    return false;
                }
            }
            String activeJti = firstNonBlankText(node, "accessJti", "atJti", "jti");
            if (accessJti.equals(activeJti)) {
                return true;
            }
            String prevJti = firstNonBlankText(node, "accessJtiPrev", "atJtiPrev");
            long prevExpSec = node.path("accessPrevExpEpochSec").asLong(
                    node.path("atPrevExpEpochSec").asLong(0L)
            );
            return !prevJti.isBlank() && accessJti.equals(prevJti) && nowEpochSec <= prevExpSec;
        } catch (Exception ex) {
            log.debug("Failed to parse Zongren Redis session entry: {}", ex.getMessage());
            return false;
        }
    }

    private static String firstNonBlankText(JsonNode node, String... fields) {
        for (String field : fields) {
            JsonNode val = node.get(field);
            if (val != null && !val.isNull()) {
                String text = val.asText("").trim();
                if (!text.isEmpty()) {
                    return text;
                }
            }
        }
        return "";
    }

    private static TrustManagerFactory loadTrustManagerFactory(String certPath) {
        if (certPath == null || certPath.isBlank()) {
            return null;
        }
        Path p = Path.of(certPath.trim());
        if (!Files.isReadable(p)) {
            return null;
        }
        try {
            byte[] pem = Files.readAllBytes(p);
            CertificateFactory cf = CertificateFactory.getInstance("X.509");
            KeyStore ks = KeyStore.getInstance(KeyStore.getDefaultType());
            ks.load(null, null);
            int idx = 0;
            for (Certificate cert : cf.generateCertificates(new ByteArrayInputStream(pem))) {
                ks.setCertificateEntry("zongren-redis-ca-" + (++idx), cert);
            }
            TrustManagerFactory tmf = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
            tmf.init(ks);
            return tmf;
        } catch (Exception ex) {
            log.warn("Could not initialize custom Redis TLS TrustManagerFactory from {}: {}", certPath, ex.getMessage());
            return null;
        }
    }

    @Override
    public void close() {
        if (ownsClient && !redisson.isShutdown()) {
            redisson.shutdown();
        }
    }
}
