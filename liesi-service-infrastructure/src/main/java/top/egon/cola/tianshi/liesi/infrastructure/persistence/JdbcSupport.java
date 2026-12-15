package top.egon.cola.tianshi.liesi.infrastructure.persistence;

import org.springframework.jdbc.support.KeyHolder;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Map;

public final class JdbcSupport {

    private JdbcSupport() {
    }

    public static OffsetDateTime toOffsetUtc(Instant instant) {
        return instant == null ? null : OffsetDateTime.ofInstant(instant, ZoneOffset.UTC);
    }

    public static Instant getInstant(ResultSet rs, String column) throws SQLException {
        Object raw = rs.getObject(column);
        if (raw == null) {
            return null;
        }
        if (raw instanceof OffsetDateTime odt) {
            return odt.toInstant();
        }
        if (raw instanceof Instant inst) {
            return inst;
        }
        if (raw instanceof Timestamp ts) {
            return ts.toInstant();
        }
        OffsetDateTime parsed = rs.getObject(column, OffsetDateTime.class);
        return parsed == null ? null : parsed.toInstant();
    }

    public static long extractGeneratedId(KeyHolder keyHolder) {
        Map<String, Object> keys = keyHolder.getKeys();
        if (keys != null && !keys.isEmpty()) {
            for (Map.Entry<String, Object> entry : keys.entrySet()) {
                if ("id".equalsIgnoreCase(entry.getKey()) && entry.getValue() instanceof Number num) {
                    return num.longValue();
                }
            }
            Object first = keys.values().iterator().next();
            if (first instanceof Number num) {
                return num.longValue();
            }
        }
        Number single = keyHolder.getKey();
        if (single != null) {
            return single.longValue();
        }
        throw new IllegalStateException("No generated primary key returned");
    }
}
