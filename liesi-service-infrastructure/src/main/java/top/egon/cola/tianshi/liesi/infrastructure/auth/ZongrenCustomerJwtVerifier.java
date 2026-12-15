package top.egon.cola.tianshi.liesi.infrastructure.auth;

import com.nimbusds.jose.JOSEObjectType;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSAVerifier;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import lombok.extern.slf4j.Slf4j;
import top.egon.cola.tianshi.liesi.common.LiesiBizException;
import top.egon.cola.tianshi.liesi.common.auth.CustomerPrincipal;
import top.egon.cola.tianshi.liesi.common.auth.ZongrenJwksKeySource;
import top.egon.cola.tianshi.liesi.domain.gateway.CustomerTokenVerifier;
import top.egon.cola.tianshi.liesi.infrastructure.config.LiesiProperties;

import java.security.interfaces.RSAPublicKey;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.Objects;

@Slf4j
public class ZongrenCustomerJwtVerifier implements CustomerTokenVerifier {

    private static final String SUB_TYPE_CUSTOMER = "CUSTOMER";
    private static final String TOKEN_USE_ACCESS = "access";
    private static final Duration CLOCK_SKEW = Duration.ofSeconds(30);
    private static final Duration JWKS_CACHE_TTL = Duration.ofMinutes(10);
    private static final Duration JWKS_REFRESH_MIN_INTERVAL = Duration.ofSeconds(5);

    private final LiesiProperties.ZongrenProperties properties;
    private final ZongrenJwksKeySource keySource;
    private final ZongrenCustomerSessionChecker sessionChecker;
    private final Clock clock;

    private volatile Map<String, RSAPublicKey> cachedKeys = Map.of();
    private volatile Instant cacheExpiresAt = Instant.EPOCH;
    private volatile Instant lastRefreshAttempt = Instant.EPOCH;
    private final Object refreshLock = new Object();

    public ZongrenCustomerJwtVerifier(
            LiesiProperties.ZongrenProperties properties,
            ZongrenJwksKeySource keySource,
            ZongrenCustomerSessionChecker sessionChecker,
            Clock clock
    ) {
        this.properties = Objects.requireNonNull(properties, "properties");
        this.keySource = Objects.requireNonNull(keySource, "keySource");
        this.sessionChecker = Objects.requireNonNull(sessionChecker, "sessionChecker");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    @Override
    public boolean isCustomerJwt(String rawToken) {
        if (rawToken == null || rawToken.isBlank()) {
            return false;
        }
        String trimmed = rawToken.trim();
        if (trimmed.indexOf('.') <= 0) {
            return false;
        }
        try {
            SignedJWT jwt = SignedJWT.parse(trimmed);
            JWTClaimsSet claims = jwt.getJWTClaimsSet();
            String subType = stringClaim(claims, "sub_type");
            if (SUB_TYPE_CUSTOMER.equalsIgnoreCase(subType)) {
                return true;
            }
            return properties.getIssuer().equals(claims.getIssuer());
        } catch (Exception ignored) {
            return false;
        }
    }

    @Override
    public CustomerPrincipal verifyAccessToken(String rawToken) {
        if (rawToken == null || rawToken.isBlank()) {
            throw LiesiBizException.unauthorized("CUSTOMER_TOKEN_MISSING", "缺少 C 端客户认证令牌", "Missing customer access token");
        }
        final SignedJWT signedJwt;
        final JWTClaimsSet claims;
        try {
            signedJwt = SignedJWT.parse(rawToken.trim());
            claims = signedJwt.getJWTClaimsSet();
        } catch (Exception ex) {
            throw LiesiBizException.unauthorized("CUSTOMER_TOKEN_MALFORMED", "客户令牌格式无效", "Malformed customer access token");
        }

        JWSHeader header = signedJwt.getHeader();
        if (!JWSAlgorithm.RS256.equals(header.getAlgorithm())) {
            throw LiesiBizException.unauthorized("CUSTOMER_TOKEN_ALG_INVALID", "不支持的签名算法", "Unsupported JWT signing algorithm");
        }
        JOSEObjectType typ = header.getType();
        if (typ != null && "refresh+jwt".equalsIgnoreCase(typ.getType())) {
            throw LiesiBizException.unauthorized("CUSTOMER_TOKEN_TYPE_INVALID", "不能使用刷新令牌访问业务接口", "Refresh token is not allowed");
        }
        String kid = header.getKeyID();
        if (kid == null || kid.isBlank()) {
            throw LiesiBizException.unauthorized("CUSTOMER_TOKEN_KID_MISSING", "客户令牌缺少密钥标识", "Customer token missing kid");
        }

        RSAPublicKey publicKey = resolvePublicKey(kid);
        try {
            if (!signedJwt.verify(new RSASSAVerifier(publicKey))) {
                throw LiesiBizException.unauthorized("CUSTOMER_TOKEN_SIGNATURE_INVALID", "客户令牌签名校验失败", "Customer token signature verification failed");
            }
        } catch (LiesiBizException ex) {
            throw ex;
        } catch (Exception ex) {
            throw LiesiBizException.unauthorized("CUSTOMER_TOKEN_SIGNATURE_INVALID", "客户令牌签名校验异常", "Customer token signature verification error");
        }

        if (!properties.getIssuer().equals(claims.getIssuer())) {
            throw LiesiBizException.unauthorized("CUSTOMER_TOKEN_ISSUER_MISMATCH", "客户令牌签发方不匹配", "Customer token issuer mismatch");
        }

        List<String> audience = claims.getAudience() != null ? claims.getAudience() : List.of();
        String expectedAud = properties.getAudience();
        if (expectedAud != null && !expectedAud.isBlank() && !audience.contains(expectedAud.trim())) {
            throw LiesiBizException.unauthorized("CUSTOMER_TOKEN_AUDIENCE_MISMATCH", "客户令牌受众不匹配", "Customer token audience mismatch");
        }

        String subType = stringClaim(claims, "sub_type");
        if (!SUB_TYPE_CUSTOMER.equals(subType)) {
            throw LiesiBizException.unauthorized("CUSTOMER_TOKEN_SUB_TYPE_INVALID", "非 C 端客户身份令牌", "Token sub_type must be CUSTOMER");
        }

        String tokenUse = stringClaim(claims, "token_use");
        if (!TOKEN_USE_ACCESS.equals(tokenUse)) {
            throw LiesiBizException.unauthorized("CUSTOMER_TOKEN_USE_INVALID", "令牌用途必须为 access", "Token token_use must be access");
        }

        Instant now = clock.instant();
        Date expDate = claims.getExpirationTime();
        if (expDate == null || now.minus(CLOCK_SKEW).isAfter(expDate.toInstant())) {
            throw LiesiBizException.unauthorized("CUSTOMER_TOKEN_EXPIRED", "登录态已过期，请重新登录", "Customer token has expired");
        }
        Date nbfDate = claims.getNotBeforeTime();
        if (nbfDate != null && now.plus(CLOCK_SKEW).isBefore(nbfDate.toInstant())) {
            throw LiesiBizException.unauthorized("CUSTOMER_TOKEN_NOT_YET_VALID", "令牌尚未生效", "Customer token is not yet valid");
        }

        String jti = claims.getJWTID();
        if (jti == null || jti.isBlank()) {
            throw LiesiBizException.unauthorized("CUSTOMER_TOKEN_JTI_MISSING", "令牌缺少唯一标识 jti", "Customer token missing jti");
        }

        Long tid = longClaimOrNull(claims, "tid");
        Long cid = longClaimOrNull(claims, "cid");
        if (cid == null || cid <= 0L) {
            cid = parseLongOrNull(claims.getSubject());
        }
        if (tid == null || tid <= 0L || cid == null || cid <= 0L) {
            throw LiesiBizException.unauthorized("CUSTOMER_TOKEN_CLAIMS_INVALID", "客户令牌主体声明不完整", "Customer token missing tid or cid");
        }

        String email = stringClaim(claims, "email");
        boolean edu = booleanClaim(claims, "edu");
        String app = stringClaim(claims, "app");
        if (app.isBlank()) {
            app = "smart-reader";
        }
        String ch = stringClaim(claims, "ch");
        if (ch.isBlank()) {
            ch = "app";
        }
        String did = stringClaim(claims, "did");

        final boolean active;
        try {
            active = sessionChecker.isSessionActive(tid, cid, ch, did, jti, now.getEpochSecond());
        } catch (Exception ex) {
            log.error("Zongren customer Redis session check error for tid={} cid={}: {}", tid, cid, ex.getMessage());
            throw LiesiBizException.unauthorized("CUSTOMER_SESSION_UNAVAILABLE", "客户会话校验暂不可用", "Customer session store unavailable");
        }
        if (!active) {
            throw LiesiBizException.unauthorized("CUSTOMER_SESSION_REVOKED", "客户会话已失效，请重新登录", "Customer session has been revoked");
        }

        return new CustomerPrincipal(tid, cid, email, edu, app, ch, did, jti);
    }

    private RSAPublicKey resolvePublicKey(String kid) {
        Instant now = clock.instant();
        Map<String, RSAPublicKey> snapshot = this.cachedKeys;
        if (now.isBefore(this.cacheExpiresAt)) {
            RSAPublicKey existing = snapshot.get(kid);
            if (existing != null) {
                return existing;
            }
        }
        synchronized (refreshLock) {
            now = clock.instant();
            if (now.isBefore(this.cacheExpiresAt)) {
                RSAPublicKey existing = this.cachedKeys.get(kid);
                if (existing != null) {
                    return existing;
                }
            }
            boolean canRefresh = this.cachedKeys.isEmpty()
                    || !now.isBefore(this.cacheExpiresAt)
                    || !now.isBefore(this.lastRefreshAttempt.plus(JWKS_REFRESH_MIN_INTERVAL));
            if (canRefresh) {
                this.lastRefreshAttempt = now;
                try {
                    Map<String, RSAPublicKey> loaded = keySource.loadKeys();
                    if (loaded != null && !loaded.isEmpty()) {
                        this.cachedKeys = loaded;
                        this.cacheExpiresAt = now.plus(JWKS_CACHE_TTL);
                    }
                } catch (Exception ex) {
                    log.warn("Failed to refresh Zongren JWKS keys: {}", ex.getMessage());
                }
            }
            RSAPublicKey resolved = this.cachedKeys.get(kid);
            if (resolved == null) {
                throw LiesiBizException.unauthorized("CUSTOMER_TOKEN_KID_UNKNOWN", "未找到匹配的客户签名公钥", "Unknown customer JWT signing key id");
            }
            return resolved;
        }
    }

    private static String stringClaim(JWTClaimsSet claims, String name) {
        Object val = claims.getClaim(name);
        return val == null ? "" : String.valueOf(val).trim();
    }

    private static boolean booleanClaim(JWTClaimsSet claims, String name) {
        Object val = claims.getClaim(name);
        if (val instanceof Boolean b) {
            return b;
        }
        return val != null && "true".equalsIgnoreCase(String.valueOf(val).trim());
    }

    private static Long longClaimOrNull(JWTClaimsSet claims, String name) {
        Object val = claims.getClaim(name);
        if (val instanceof Number n) {
            return n.longValue();
        }
        if (val instanceof String s && !s.isBlank()) {
            return parseLongOrNull(s);
        }
        return null;
    }

    private static Long parseLongOrNull(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            return Long.parseLong(raw.trim());
        } catch (NumberFormatException ignored) {
            return null;
        }
    }
}
