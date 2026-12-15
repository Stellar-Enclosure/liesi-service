package top.egon.cola.tianshi.liesi.infrastructure.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.ArrayList;
import java.util.List;

@Data
@ConfigurationProperties(prefix = "liesi")
public class LiesiProperties {

    private final ZongrenProperties zongren = new ZongrenProperties();
    private final BoduProperties bodu = new BoduProperties();

    @Data
    public static class ZongrenProperties {
        private String issuer = "https://zongren.stellar.internal";
        private String jwksUri = "http://zongren-service:8080/.well-known/jwks.json";
        private String audience = "stellar-toc";
        private String redisKeyPrefix = "stellar:zr:sess";
    }

    @Data
    public static class BoduProperties {
        private String internalBaseUrl = "http://bodu-service:8080";
        private String audience = "bodu";
        private List<String> scopes = new ArrayList<>(List.of("bodu:grant", "bodu:quota"));
    }
}
