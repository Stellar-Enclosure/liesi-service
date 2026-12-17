package top.egon.cola.tianshi.liesi.infrastructure.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import top.egon.cola.platform.tianquan.auth.starter.TianquanAuthProperties;
import top.egon.cola.platform.tianquan.auth.starter.TianquanClientCredentialsClient;
import top.egon.cola.tianshi.liesi.domain.gateway.BoduRewardGateway;
import top.egon.cola.tianshi.liesi.domain.gateway.CustomerTokenVerifier;
import top.egon.cola.tianshi.liesi.infrastructure.auth.ZongrenCustomerJwtVerifier;
import top.egon.cola.tianshi.liesi.infrastructure.gateway.HttpBoduRewardGateway;
import top.egon.cola.tianshi.zongren.auth.starter.ZongrenAuthAutoConfiguration;

@AutoConfiguration(after = ZongrenAuthAutoConfiguration.class)
@EnableConfigurationProperties(LiesiProperties.class)
public class LiesiInfrastructureConfiguration {

    @Bean("liesiCustomerTokenVerifier")
    @ConditionalOnMissingBean(CustomerTokenVerifier.class)
    public CustomerTokenVerifier liesiCustomerTokenVerifier(
            top.egon.cola.tianshi.zongren.auth.starter.ZongrenCustomerJwtVerifier starterVerifier
    ) {
        return new ZongrenCustomerJwtVerifier(starterVerifier);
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
