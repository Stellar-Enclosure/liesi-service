package top.egon.cola.tianshi.liesi.infrastructure.auth;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.redisson.api.RMap;
import org.redisson.api.RedissonClient;
import org.redisson.client.codec.StringCodec;
import top.egon.cola.tianshi.zongren.auth.starter.RedissonZongrenSessionChecker;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class RedissonZongrenCustomerSessionCheckerTest {

    @Test
    @SuppressWarnings("unchecked")
    void validatesZongrenRedisSessionHashSlotsAndGraceRotation() {
        RedissonClient redisson = mock(RedissonClient.class);
        RMap<String, String> rmap = mock(RMap.class);
        when(redisson.<String, String>getMap("stellar:zr:sess:1:5001", StringCodec.INSTANCE)).thenReturn(rmap);

        Instant now = Instant.now();
        long nowSec = now.getEpochSecond();
        String futureExp = Instant.ofEpochSecond(nowSec + 3600).toString();
        String activeSlotJson = """
                {"sessionId":"s-1","accessJti":"jti-current","accessJtiPrev":"jti-prev","accessPrevExpEpochSec":%d,"refreshExpiresAt":"%s"}
                """.formatted(nowSec + 30, futureExp);
        when(rmap.get("desktop:dev-mac")).thenReturn(activeSlotJson);

        RedissonZongrenSessionChecker checker = new RedissonZongrenSessionChecker(
                redisson, new ObjectMapper(), "stellar:zr:sess", false
        );

        assertThat(checker.isCustomerSessionActive(1L, 5001L, "desktop", "dev-mac", "jti-current", now)).isTrue();
        assertThat(checker.isCustomerSessionActive(1L, 5001L, "desktop", "dev-mac", "jti-prev", now)).isTrue();
        assertThat(checker.isCustomerSessionActive(1L, 5001L, "desktop", "dev-mac", "jti-revoked", now)).isFalse();
    }
}
