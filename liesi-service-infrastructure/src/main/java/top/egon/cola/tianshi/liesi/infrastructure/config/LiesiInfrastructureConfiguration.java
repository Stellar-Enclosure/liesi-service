package top.egon.cola.tianshi.liesi.infrastructure.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import top.egon.cola.platform.tianquan.auth.starter.TianquanAuthProperties;
import top.egon.cola.platform.tianquan.auth.starter.TianquanClientCredentialsClient;
import top.egon.cola.platform.tianquan.auth.starter.TianquanJwtVerifier;
import top.egon.cola.tianshi.liesi.common.auth.ZongrenJwksKeySource;
import top.egon.cola.tianshi.liesi.domain.gateway.BoduRewardGateway;
import top.egon.cola.tianshi.liesi.domain.gateway.CustomerTokenVerifier;
import top.egon.cola.tianshi.liesi.infrastructure.auth.RedissonZongrenCustomerSessionChecker;
import top.egon.cola.tianshi.liesi.infrastructure.auth.ZongrenCustomerJwtVerifier;
import top.egon.cola.tianshi.liesi.infrastructure.auth.ZongrenCustomerSessionChecker;
import top.egon.cola.tianshi.liesi.infrastructure.gateway.HttpBoduRewardGateway;

import java.time.Clock;

@Slf4j
@AutoConfiguration
@EnableConfigurationProperties(LiesiProperties.class)
public class LiesiInfrastructureConfiguration {

    @Bean("zongrenJwksKeySource")
    @ConditionalOnMissingBean(ZongrenJwksKeySource.class)
    public ZongrenJwksKeySource zongrenJwksKeySource(
            LiesiProperties liesiProperties,
            TianquanAuthProperties tianquanAuthProperties
    ) {
        TianquanJwtVerifier.JwksKeySource httpSource = TianquanJwtVerifier.createHttpJwksSource(
                liesiProperties.getZongren().getJwksUri(),
                tianquanAuthProperties.getTrustCertPath()
        );
        return httpSource::loadKeys;
    }

    @Bean("zongrenCustomerSessionChecker")
    @ConditionalOnMissingBean(ZongrenCustomerSessionChecker.class)
    public ZongrenCustomerSessionChecker zongrenCustomerSessionChecker(
            LiesiProperties liesiProperties,
            TianquanAuthProperties tianquanAuthProperties,
            ObjectProvider<ObjectMapper> objectMapperProvider
    ) {
        if (!tianquanAuthProperties.getRedis().isEnabled()) {
            log.info("Zongren customer session checker running in stateless JWT mode (tianquan.auth.redis.enabled=false)");
            return (tenantId, customerId, channel, deviceId, accessJti, nowEpochSec) -> true;
        }
        ObjectMapper mapper = resolveObjectMapper(objectMapperProvider);
        log.info("Zongren customer session checker connected to Redis (keyPrefix={})",
                liesiProperties.getZongren().getRedisKeyPrefix());
        return RedissonZongrenCustomerSessionChecker.fromRedisProperties(
                tianquanAuthProperties.getRedis(),
                mapper,
                liesiProperties.getZongren().getRedisKeyPrefix()
        );
    }

    @Bean("zongrenCustomerJwtVerifier")
    @ConditionalOnMissingBean(CustomerTokenVerifier.class)
    public CustomerTokenVerifier zongrenCustomerJwtVerifier(
            LiesiProperties liesiProperties,
            ZongrenJwksKeySource zongrenJwksKeySource,
            ZongrenCustomerSessionChecker sessionChecker,
            ObjectProvider<Clock> clockProvider
    ) {
        Clock clock = clockProvider.getIfUnique(Clock::systemUTC);
        return new ZongrenCustomerJwtVerifier(
                liesiProperties.getZongren(),
                zongrenJwksKeySource,
                sessionChecker,
                clock
        );
    }

    @Bean("boduRewardGateway")
    @ConditionalOnMissingBean(BoduRewardGateway.class)
    public BoduRewardGateway boduRewardGateway(
            LiesiProperties liesiProperties,
            TianquanAuthProperties tianquanAuthProperties,
            TianquanClientCredentialsClient credentialsClient,
            ObjectProvider<ObjectMapper> objectMapperProvider
    ) {
        ObjectMapper mapper = resolveObjectMapper(objectMapperProvider);
        return new HttpBoduRewardGateway(
                liesiProperties.getBodu(),
                tianquanAuthProperties,
                credentialsClient,
                mapper
        );
    }

    private static ObjectMapper resolveObjectMapper(ObjectProvider<ObjectMapper> provider) {
        return provider.getIfUnique(() -> provider.orderedStream().findFirst().orElseGet(ObjectMapper::new));
    }
}
