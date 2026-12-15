package top.egon.cola.tianshi.liesi.common.auth;

import java.security.interfaces.RSAPublicKey;
import java.util.Map;

@FunctionalInterface
public interface ZongrenJwksKeySource {
    Map<String, RSAPublicKey> loadKeys() throws Exception;
}
