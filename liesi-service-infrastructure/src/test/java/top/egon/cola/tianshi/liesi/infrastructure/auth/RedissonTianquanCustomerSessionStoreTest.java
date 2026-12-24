package top.egon.cola.tianshi.liesi.infrastructure.auth;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.redisson.api.RMap;
import org.redisson.api.RedissonClient;
import org.redisson.client.codec.StringCodec;
import top.egon.cola.platform.tianquan.auth.starter.RedissonTianquanSessionStore;
import top.egon.cola.platform.tianquan.auth.starter.TianquanCustomerSessionRecordVO;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class RedissonTianquanCustomerSessionStoreTest {

    @Test
    @SuppressWarnings("unchecked")
    void validatesTianquanCustomerRedisSessionHashSlotsAndGraceRotation() throws Exception {
        RedissonClient redisson = mock(RedissonClient.class);
        RMap<String, String> rmap = mock(RMap.class);
        when(redisson.<String, String>getMap("stellar:tq:sess:cust:1:5001", StringCodec.INSTANCE)).thenReturn(rmap);

        ObjectMapper mapper = new ObjectMapper();
        Instant now = Instant.now();
        long nowSec = now.getEpochSecond();
        TianquanCustomerSessionRecordVO slotRecord = new TianquanCustomerSessionRecordVO(
                "s-1",
                "desktop",
                "dev-mac",
                "smart-reader",
                "jti-current",
                "jti-prev",
                nowSec + 30,
                "rt-current",
                null,
                0L,
                Instant.ofEpochSecond(nowSec + 900).toString(),
                Instant.ofEpochSecond(nowSec + 3600).toString(),
                now.toString(),
                nowSec,
                "127.0.0.1",
                "SmartReader/macOS",
                "reader@example.com",
                "",
                "Reader",
                false
        );
        when(rmap.get("desktop:dev-mac")).thenReturn(mapper.writeValueAsString(slotRecord));

        RedissonTianquanSessionStore store = new RedissonTianquanSessionStore(
                redisson, mapper, "stellar:tq:sess", false
        );

        assertThat(store.isCustomerAccessTokenActive(1L, 5001L, "desktop", "dev-mac", "jti-current", nowSec)).isTrue();
        assertThat(store.isCustomerAccessTokenActive(1L, 5001L, "desktop", "dev-mac", "jti-prev", nowSec)).isTrue();
        assertThat(store.isCustomerAccessTokenActive(1L, 5001L, "desktop", "dev-mac", "jti-revoked", nowSec)).isFalse();
    }
}
