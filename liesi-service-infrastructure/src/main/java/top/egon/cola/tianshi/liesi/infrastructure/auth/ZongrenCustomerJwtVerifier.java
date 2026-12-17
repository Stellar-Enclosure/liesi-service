package top.egon.cola.tianshi.liesi.infrastructure.auth;

import lombok.RequiredArgsConstructor;
import top.egon.cola.tianshi.liesi.common.LiesiBizException;
import top.egon.cola.tianshi.liesi.common.auth.CustomerPrincipal;
import top.egon.cola.tianshi.liesi.domain.gateway.CustomerTokenVerifier;
import top.egon.cola.tianshi.zongren.auth.starter.ZongrenCustomerPrincipalVO;
import top.egon.cola.tianshi.zongren.auth.starter.ZongrenJwtVerificationException;

@RequiredArgsConstructor
public class ZongrenCustomerJwtVerifier implements CustomerTokenVerifier {

    private final top.egon.cola.tianshi.zongren.auth.starter.ZongrenCustomerJwtVerifier delegate;

    @Override
    public boolean isCustomerJwt(String rawToken) {
        return delegate.isCustomerJwt(rawToken);
    }

    @Override
    public CustomerPrincipal verifyAccessToken(String rawToken) {
        try {
            ZongrenCustomerPrincipalVO verified = delegate.verifyAccessToken(rawToken);
            return new CustomerPrincipal(
                    verified.tenantId(),
                    verified.customerId(),
                    verified.email(),
                    verified.eduVerified(),
                    verified.appCode(),
                    verified.channel(),
                    verified.deviceId(),
                    verified.jti()
            );
        } catch (ZongrenJwtVerificationException ex) {
            throw LiesiBizException.unauthorized(ex.getErrorCode(), ex.getMessageZh(), ex.getMessageEn());
        }
    }
}
