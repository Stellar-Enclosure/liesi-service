package top.egon.cola.tianshi.liesi.application.impl;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import top.egon.cola.tianshi.liesi.application.LiesiAuthApplicationService;
import top.egon.cola.tianshi.liesi.common.auth.CustomerPrincipal;
import top.egon.cola.tianshi.liesi.domain.gateway.CustomerTokenVerifier;

@Service
@RequiredArgsConstructor
public class LiesiAuthApplicationServiceImpl implements LiesiAuthApplicationService {

    private final CustomerTokenVerifier customerTokenVerifier;

    @Override
    public boolean isCustomerJwt(String rawToken) {
        return customerTokenVerifier.isCustomerJwt(rawToken);
    }

    @Override
    public CustomerPrincipal verifyCustomerAccessToken(String rawToken) {
        return customerTokenVerifier.verifyAccessToken(rawToken);
    }
}
