package top.egon.cola.tianshi.liesi.domain.gateway;

import top.egon.cola.tianshi.liesi.common.auth.CustomerPrincipal;

public interface CustomerTokenVerifier {

    boolean isCustomerJwt(String rawToken);

    CustomerPrincipal verifyAccessToken(String rawToken);
}
