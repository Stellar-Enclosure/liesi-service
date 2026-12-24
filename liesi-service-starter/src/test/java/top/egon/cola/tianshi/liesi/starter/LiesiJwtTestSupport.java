package top.egon.cola.tianshi.liesi.starter;

import com.nimbusds.jose.JOSEObjectType;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import top.egon.cola.platform.tianquan.auth.starter.TianquanCustomerSessionRecordVO;
import top.egon.cola.platform.tianquan.auth.starter.TianquanJwtVerifier;
import top.egon.cola.platform.tianquan.auth.starter.TianquanSessionRecordVO;
import top.egon.cola.platform.tianquan.auth.starter.TianquanSessionStore;

import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.UUID;

final class LiesiJwtTestSupport {

    static final String TIANQUAN_KID = "tq-test-key-2026";
    static final String TIANQUAN_ISSUER = "https://tianquan.stellar.internal";

    static final KeyPair TIANQUAN_KEY_PAIR = generateRsaKeyPair();

    private LiesiJwtTestSupport() {
    }

    static RSAPublicKey tianquanPublicKey() {
        return (RSAPublicKey) TIANQUAN_KEY_PAIR.getPublic();
    }

    static String signCustomerToken(
            TianquanSessionStore sessionStore,
            long tenantId,
            long customerId,
            String email,
            boolean eduVerified,
            String appCode,
            String channel,
            String deviceId
    ) {
        try {
            Instant now = Instant.now();
            String atJti = "tq-cust-at-" + UUID.randomUUID();
            String rtJti = "tq-cust-rt-" + UUID.randomUUID();
            String sid = "csid-" + UUID.randomUUID();
            String normalizedChannel = TianquanCustomerSessionRecordVO.normalizeTocChannel(channel);
            String normalizedDeviceId = TianquanCustomerSessionRecordVO.normalizeDeviceId(deviceId);

            sessionStore.saveCustomerDeviceSession(
                    tenantId,
                    customerId,
                    new TianquanCustomerSessionRecordVO(
                            sid,
                            normalizedChannel,
                            normalizedDeviceId,
                            appCode,
                            atJti,
                            null,
                            0L,
                            rtJti,
                            null,
                            0L,
                            now.plusSeconds(900).toString(),
                            now.plusSeconds(86400).toString(),
                            now.toString(),
                            now.getEpochSecond(),
                            "127.0.0.1",
                            "JUnit",
                            email,
                            "",
                            "Reader",
                            eduVerified
                    ),
                    10,
                    86400L
            );

            JWTClaimsSet claims = new JWTClaimsSet.Builder()
                    .issuer(TIANQUAN_ISSUER)
                    .subject("c:" + customerId)
                    .audience(List.of(TianquanJwtVerifier.AUDIENCE_TOC))
                    .issueTime(Date.from(now))
                    .expirationTime(Date.from(now.plusSeconds(900)))
                    .jwtID(atJti)
                    .claim("sub_type", TianquanJwtVerifier.SUB_TYPE_CUSTOMER)
                    .claim("tid", tenantId)
                    .claim("tcode", "control")
                    .claim("cid", customerId)
                    .claim("sid", sid)
                    .claim("email", email)
                    .claim("nickname", "Reader")
                    .claim("edu", eduVerified)
                    .claim("app", appCode)
                    .claim("ch", normalizedChannel)
                    .claim("did", normalizedDeviceId)
                    .build();
            JWSHeader header = new JWSHeader.Builder(JWSAlgorithm.RS256)
                    .type(new JOSEObjectType(TianquanJwtVerifier.TYP_ACCESS))
                    .keyID(TIANQUAN_KID)
                    .build();
            SignedJWT jwt = new SignedJWT(header, claims);
            jwt.sign(new RSASSASigner((RSAPrivateKey) TIANQUAN_KEY_PAIR.getPrivate()));
            return jwt.serialize();
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to sign customer test JWT", ex);
        }
    }

    static String signStaffToken(
            TianquanSessionStore sessionStore,
            long tenantId,
            String tenantCode,
            long userId,
            String username,
            boolean superAdmin
    ) {
        try {
            Instant now = Instant.now();
            String atJti = "tq-at-" + UUID.randomUUID();
            String rtJti = "tq-rt-" + UUID.randomUUID();
            String sid = "sid-" + UUID.randomUUID();

            sessionStore.saveSession(
                    tenantId,
                    userId,
                    "web",
                    new TianquanSessionRecordVO(
                            sid,
                            atJti,
                            null,
                            0L,
                            rtJti,
                            null,
                            0L,
                            now.plusSeconds(900).toString(),
                            now.plusSeconds(86400).toString(),
                            now.toString(),
                            "127.0.0.1",
                            "JUnit",
                            tenantCode,
                            username,
                            superAdmin,
                            1L,
                            1L
                    ),
                    86400L
            );

            JWTClaimsSet claims = new JWTClaimsSet.Builder()
                    .issuer(TIANQUAN_ISSUER)
                    .subject(String.valueOf(userId))
                    .audience(List.of("stellar-portal"))
                    .issueTime(Date.from(now))
                    .expirationTime(Date.from(now.plusSeconds(900)))
                    .jwtID(atJti)
                    .claim("sub_type", TianquanJwtVerifier.SUB_TYPE_USER)
                    .claim("tid", tenantId)
                    .claim("tcode", tenantCode)
                    .claim("sid", sid)
                    .claim("ch", "web")
                    .claim("uname", username)
                    .claim("sa", superAdmin)
                    .claim("roles", List.of("LIESI_OPS_ADMIN"))
                    .build();
            JWSHeader header = new JWSHeader.Builder(JWSAlgorithm.RS256)
                    .type(new JOSEObjectType(TianquanJwtVerifier.TYP_ACCESS))
                    .keyID(TIANQUAN_KID)
                    .build();
            SignedJWT jwt = new SignedJWT(header, claims);
            jwt.sign(new RSASSASigner((RSAPrivateKey) TIANQUAN_KEY_PAIR.getPrivate()));
            return jwt.serialize();
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to sign staff test JWT", ex);
        }
    }

    static String signServiceToken(String clientId, String audience, String scope) {
        try {
            Instant now = Instant.now();
            JWTClaimsSet claims = new JWTClaimsSet.Builder()
                    .issuer(TIANQUAN_ISSUER)
                    .subject(clientId)
                    .audience(List.of(audience))
                    .issueTime(Date.from(now))
                    .expirationTime(Date.from(now.plusSeconds(1800)))
                    .jwtID("tq-m2m-" + UUID.randomUUID())
                    .claim("sub_type", TianquanJwtVerifier.SUB_TYPE_CLIENT)
                    .claim("client_id", clientId)
                    .claim("scope", scope)
                    .claim("tid", 1L)
                    .claim("tcode", "control")
                    .build();
            JWSHeader header = new JWSHeader.Builder(JWSAlgorithm.RS256)
                    .type(new JOSEObjectType(TianquanJwtVerifier.TYP_ACCESS))
                    .keyID(TIANQUAN_KID)
                    .build();
            SignedJWT jwt = new SignedJWT(header, claims);
            jwt.sign(new RSASSASigner((RSAPrivateKey) TIANQUAN_KEY_PAIR.getPrivate()));
            return jwt.serialize();
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to sign M2M test JWT", ex);
        }
    }

    private static KeyPair generateRsaKeyPair() {
        try {
            KeyPairGenerator gen = KeyPairGenerator.getInstance("RSA");
            gen.initialize(2048);
            return gen.generateKeyPair();
        } catch (Exception ex) {
            throw new IllegalStateException("RSA KeyPairGenerator unavailable", ex);
        }
    }
}
