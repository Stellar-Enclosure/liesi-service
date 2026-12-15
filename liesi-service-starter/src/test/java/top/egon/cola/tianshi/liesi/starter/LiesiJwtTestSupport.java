package top.egon.cola.tianshi.liesi.starter;

import com.nimbusds.jose.JOSEObjectType;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;

import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.UUID;

final class LiesiJwtTestSupport {

    static final String ZONGREN_KID = "zr-test-key-2026";
    static final String TIANQUAN_KID = "tq-test-key-2026";
    static final String ZONGREN_ISSUER = "https://zongren.stellar.internal";
    static final String TIANQUAN_ISSUER = "https://tianquan.stellar.internal";

    static final KeyPair ZONGREN_KEY_PAIR = generateRsaKeyPair();
    static final KeyPair TIANQUAN_KEY_PAIR = generateRsaKeyPair();

    private LiesiJwtTestSupport() {
    }

    static RSAPublicKey zongrenPublicKey() {
        return (RSAPublicKey) ZONGREN_KEY_PAIR.getPublic();
    }

    static RSAPublicKey tianquanPublicKey() {
        return (RSAPublicKey) TIANQUAN_KEY_PAIR.getPublic();
    }

    static String signCustomerToken(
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
            JWTClaimsSet claims = new JWTClaimsSet.Builder()
                    .issuer(ZONGREN_ISSUER)
                    .subject(String.valueOf(customerId))
                    .audience(List.of("stellar-toc"))
                    .issueTime(Date.from(now))
                    .expirationTime(Date.from(now.plusSeconds(900)))
                    .jwtID("zr-at-" + UUID.randomUUID())
                    .claim("sub_type", "CUSTOMER")
                    .claim("token_use", "access")
                    .claim("tid", tenantId)
                    .claim("cid", customerId)
                    .claim("email", email)
                    .claim("edu", eduVerified)
                    .claim("app", appCode)
                    .claim("ch", channel)
                    .claim("did", deviceId)
                    .build();
            JWSHeader header = new JWSHeader.Builder(JWSAlgorithm.RS256)
                    .type(new JOSEObjectType("at+jwt"))
                    .keyID(ZONGREN_KID)
                    .build();
            SignedJWT jwt = new SignedJWT(header, claims);
            jwt.sign(new RSASSASigner((RSAPrivateKey) ZONGREN_KEY_PAIR.getPrivate()));
            return jwt.serialize();
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to sign customer test JWT", ex);
        }
    }

    static String signStaffToken(long tenantId, String tenantCode, long userId, String username, boolean superAdmin) {
        try {
            Instant now = Instant.now();
            JWTClaimsSet claims = new JWTClaimsSet.Builder()
                    .issuer(TIANQUAN_ISSUER)
                    .subject(String.valueOf(userId))
                    .audience(List.of("stellar-portal"))
                    .issueTime(Date.from(now))
                    .expirationTime(Date.from(now.plusSeconds(900)))
                    .jwtID("tq-at-" + UUID.randomUUID())
                    .claim("sub_type", "USER")
                    .claim("tid", tenantId)
                    .claim("tcode", tenantCode)
                    .claim("sid", "sid-" + UUID.randomUUID())
                    .claim("ch", "web")
                    .claim("uname", username)
                    .claim("sa", superAdmin)
                    .claim("roles", List.of("LIESI_OPS_ADMIN"))
                    .build();
            JWSHeader header = new JWSHeader.Builder(JWSAlgorithm.RS256)
                    .type(new JOSEObjectType("at+jwt"))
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
                    .claim("sub_type", "CLIENT")
                    .claim("client_id", clientId)
                    .claim("scope", scope)
                    .claim("tid", 1L)
                    .claim("tcode", "control")
                    .build();
            JWSHeader header = new JWSHeader.Builder(JWSAlgorithm.RS256)
                    .type(new JOSEObjectType("at+jwt"))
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
