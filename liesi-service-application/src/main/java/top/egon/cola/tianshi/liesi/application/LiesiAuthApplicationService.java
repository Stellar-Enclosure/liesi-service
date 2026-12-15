package top.egon.cola.tianshi.liesi.application;

import top.egon.cola.tianshi.liesi.common.auth.CustomerPrincipal;

public interface LiesiAuthApplicationService {

    boolean isCustomerJwt(String rawToken);

    CustomerPrincipal verifyCustomerAccessToken(String rawToken);
}
