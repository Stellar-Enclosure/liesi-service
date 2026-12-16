package top.egon.cola.tianshi.liesi.adapter.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.DispatcherType;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.filter.OncePerRequestFilter;
import top.egon.cola.platform.tianquan.auth.starter.TianquanAuthProperties;
import top.egon.cola.platform.tianquan.auth.starter.TianquanJwtVerificationException;
import top.egon.cola.platform.tianquan.auth.starter.TianquanJwtVerifier;
import top.egon.cola.platform.tianquan.auth.starter.TianquanVerifiedJwtVO;
import top.egon.cola.platform.tianquan.auth.starter.datascope.TianquanDataScopeContext;
import top.egon.cola.platform.tianquan.auth.starter.datascope.TianquanDataScopeProvider;
import top.egon.cola.platform.tianquan.auth.starter.datascope.TianquanMeDataScopeVO;
import top.egon.cola.tianshi.liesi.application.LiesiAuthApplicationService;
import top.egon.cola.tianshi.liesi.common.LiesiApiResponse;
import top.egon.cola.tianshi.liesi.common.LiesiBizException;
import top.egon.cola.tianshi.liesi.common.LiesiLocale;
import top.egon.cola.tianshi.liesi.common.auth.CustomerPrincipal;
import top.egon.cola.tianshi.liesi.common.auth.ServicePrincipal;
import top.egon.cola.tianshi.liesi.common.auth.StaffPrincipal;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;

@Slf4j
@Configuration(proxyBeanMethods = false)
@EnableWebSecurity
public class LiesiSecurityConfiguration {

    public static final String AUTHORITY_TOC_CUSTOMER = "ROLE_TOC_CUSTOMER";
    public static final String AUTHORITY_TOB_STAFF = "ROLE_TOB_STAFF";
    public static final String AUTHORITY_M2M_SERVICE = "ROLE_M2M_SERVICE";

    @Bean
    public SecurityFilterChain liesiSecurityFilterChain(
            HttpSecurity http,
            LiesiAuthApplicationService liesiAuthService,
            TianquanJwtVerifier tianquanJwtVerifier,
            TianquanAuthProperties tianquanAuthProperties,
            ObjectProvider<TianquanDataScopeProvider> dataScopeProvider,
            ObjectMapper objectMapper
    ) throws Exception {
        ThreePlaneJwtFilter filter = new ThreePlaneJwtFilter(
                liesiAuthService,
                tianquanJwtVerifier,
                tianquanAuthProperties,
                dataScopeProvider,
                objectMapper
        );

        http
                .csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(sm -> sm.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        .dispatcherTypeMatchers(DispatcherType.ERROR, DispatcherType.FORWARD).permitAll()
                        .requestMatchers("/error", "/actuator/health/**", "/actuator/info", "/actuator/prometheus").permitAll()
                        .requestMatchers("/api/v1/liesi/app/**").hasAuthority(AUTHORITY_TOC_CUSTOMER)
                        .requestMatchers("/api/v1/liesi/admin/**").hasAuthority(AUTHORITY_TOB_STAFF)
                        .requestMatchers("/api/v1/liesi/internal/**").hasAuthority(AUTHORITY_M2M_SERVICE)
                        .anyRequest().authenticated()
                )
                .addFilterBefore(filter, UsernamePasswordAuthenticationFilter.class)
                .exceptionHandling(ex -> ex
                        .authenticationEntryPoint((req, resp, e) -> writeJsonError(
                                req, resp, objectMapper, 401,
                                "缺少有效认证凭据或身份平面不匹配",
                                "Missing valid credentials or authentication plane mismatch"
                        ))
                        .accessDeniedHandler((req, resp, e) -> writeJsonError(
                                req, resp, objectMapper, 403,
                                "无权访问该资源",
                                "Access denied"
                        ))
                );
        return http.build();
    }

    static void writeJsonError(
            HttpServletRequest req,
            HttpServletResponse resp,
            ObjectMapper objectMapper,
            int status,
            String zh,
            String en
    ) throws IOException {
        LiesiLocale locale = LiesiLocale.fromAcceptLanguage(req.getHeader(HttpHeaders.ACCEPT_LANGUAGE));
        resp.setStatus(status);
        resp.setHeader(HttpHeaders.CACHE_CONTROL, "no-store");
        resp.setCharacterEncoding(StandardCharsets.UTF_8.name());
        resp.setContentType(MediaType.APPLICATION_JSON_VALUE);
        resp.getWriter().write(objectMapper.writeValueAsString(
                LiesiApiResponse.fail(status, locale.pick(zh, en))
        ));
    }

    static final class ThreePlaneJwtFilter extends OncePerRequestFilter {

        private final LiesiAuthApplicationService liesiAuthService;
        private final TianquanJwtVerifier tianquanJwtVerifier;
        private final TianquanAuthProperties tianquanAuthProperties;
        private final ObjectProvider<TianquanDataScopeProvider> dataScopeProvider;
        private final ObjectMapper objectMapper;

        ThreePlaneJwtFilter(
                LiesiAuthApplicationService liesiAuthService,
                TianquanJwtVerifier tianquanJwtVerifier,
                TianquanAuthProperties tianquanAuthProperties,
                ObjectProvider<TianquanDataScopeProvider> dataScopeProvider,
                ObjectMapper objectMapper
        ) {
            this.liesiAuthService = liesiAuthService;
            this.tianquanJwtVerifier = tianquanJwtVerifier;
            this.tianquanAuthProperties = tianquanAuthProperties;
            this.dataScopeProvider = dataScopeProvider;
            this.objectMapper = objectMapper;
        }

        @Override
        protected void doFilterInternal(
                HttpServletRequest req,
                HttpServletResponse resp,
                FilterChain chain
        ) throws ServletException, IOException {
            String path = req.getRequestURI();
            String contextPath = req.getContextPath();
            if (contextPath != null && !contextPath.isEmpty() && path.startsWith(contextPath)) {
                path = path.substring(contextPath.length());
            }

            String authHeader = req.getHeader(HttpHeaders.AUTHORIZATION);
            if (authHeader == null || !authHeader.startsWith("Bearer ")) {
                chain.doFilter(req, resp);
                return;
            }
            String token = authHeader.substring(7).trim();
            if (token.isEmpty()) {
                chain.doFilter(req, resp);
                return;
            }

            if (path.startsWith("/api/v1/liesi/app/")) {
                if (tianquanJwtVerifier.isTianquanJwt(token)) {
                    writeJsonError(req, resp, objectMapper, 401,
                            "C 端接口拒绝企业职员或服务令牌",
                            "ToB staff or M2M tokens are rejected on C-end app endpoints");
                    return;
                }
                try {
                    CustomerPrincipal customer = liesiAuthService.verifyCustomerAccessToken(token);
                    var auth = UsernamePasswordAuthenticationToken.authenticated(
                            customer,
                            token,
                            List.of(new SimpleGrantedAuthority(AUTHORITY_TOC_CUSTOMER))
                    );
                    SecurityContextHolder.getContext().setAuthentication(auth);
                } catch (LiesiBizException ex) {
                    writeJsonError(req, resp, objectMapper, 401, ex.getMessageZh(), ex.getMessageEn());
                    return;
                }
                chain.doFilter(req, resp);
                return;
            }

            if (path.startsWith("/api/v1/liesi/admin/") || path.startsWith("/api/v1/liesi/internal/")) {
                if (liesiAuthService.isCustomerJwt(token)) {
                    writeJsonError(req, resp, objectMapper, 401,
                            "管理面与内部面拒绝 C 端客户令牌",
                            "ToC customer tokens are rejected on admin and internal endpoints");
                    return;
                }
                final TianquanVerifiedJwtVO verified;
                try {
                    verified = tianquanAuthProperties.getRedis().isEnabled()
                            ? tianquanJwtVerifier.verifyAccessToken(token)
                            : tianquanJwtVerifier.verifyAccessTokenSignatureOnly(token);
                } catch (TianquanJwtVerificationException ex) {
                    writeJsonError(req, resp, objectMapper, 401, ex.getMessage(), "Invalid Tianquan access token");
                    return;
                }

                if (path.startsWith("/api/v1/liesi/admin/")) {
                    if (verified.kind() != TianquanVerifiedJwtVO.TokenKind.USER_ACCESS) {
                        writeJsonError(req, resp, objectMapper, 401,
                                "运营管理面仅允许天权企业职员令牌访问",
                                "Admin endpoints require a Tianquan staff user access token");
                        return;
                    }
                    StaffPrincipal staff = new StaffPrincipal(
                            verified.tenantId(),
                            verified.tenantCode(),
                            verified.userId(),
                            verified.username(),
                            verified.superAdmin(),
                            verified.roles(),
                            verified.jti()
                    );
                    var auth = UsernamePasswordAuthenticationToken.authenticated(
                            staff,
                            token,
                            List.of(new SimpleGrantedAuthority(AUTHORITY_TOB_STAFF))
                    );
                    SecurityContextHolder.getContext().setAuthentication(auth);

                    TianquanMeDataScopeVO dataScope = null;
                    if (TianquanDataScopeContext.currentActor() == null
                            && tianquanAuthProperties.getDataScope().isEnabled()) {
                        TianquanDataScopeProvider provider = dataScopeProvider.getIfAvailable();
                        if (provider != null) {
                            String appCode = tianquanAuthProperties.getDataScope().getAppCode();
                            try {
                                dataScope = provider.load(token, appCode).orElse(null);
                            } catch (RuntimeException ex) {
                                if (tianquanAuthProperties.getDataScope().isFailClosed()) {
                                    log.warn("Failed to resolve Tianquan DataScope (failClosed=true): {}", ex.getMessage());
                                    SecurityContextHolder.clearContext();
                                    writeJsonError(req, resp, objectMapper, 403,
                                            "无法验证当前账号的数据权限范围",
                                            "Unable to resolve RBAC3 data scope");
                                    return;
                                }
                                log.warn("Failed to resolve Tianquan DataScope (failClosed=false): {}", ex.getMessage());
                            }
                            if (dataScope == null && tianquanAuthProperties.getDataScope().isFailClosed()) {
                                SecurityContextHolder.clearContext();
                                writeJsonError(req, resp, objectMapper, 403,
                                        "无法验证当前账号的数据权限范围",
                                        "Unable to resolve RBAC3 data scope");
                                return;
                            }
                        }
                    }
                    if (dataScope != null) {
                        try (TianquanDataScopeContext.ScopeToken ignored = TianquanDataScopeContext.openActor(dataScope)) {
                            chain.doFilter(req, resp);
                        }
                    } else {
                        chain.doFilter(req, resp);
                    }
                    return;
                } else {
                    if (verified.kind() != TianquanVerifiedJwtVO.TokenKind.SERVICE_ACCESS) {
                        writeJsonError(req, resp, objectMapper, 401,
                                "内部服务面仅允许天权 M2M 服务令牌访问",
                                "Internal endpoints require a Tianquan M2M service access token");
                        return;
                    }
                    ServicePrincipal svc = new ServicePrincipal(
                            verified.tenantId(),
                            verified.tenantCode(),
                            verified.clientId(),
                            verified.scopes(),
                            verified.jti()
                    );
                    var auth = UsernamePasswordAuthenticationToken.authenticated(
                            svc,
                            token,
                            List.of(new SimpleGrantedAuthority(AUTHORITY_M2M_SERVICE))
                    );
                    SecurityContextHolder.getContext().setAuthentication(auth);
                }
            }

            chain.doFilter(req, resp);
        }
    }
}
