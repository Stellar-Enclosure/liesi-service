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
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.server.resource.web.authentication.BearerTokenAuthenticationFilter;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.web.filter.OncePerRequestFilter;
import top.egon.cola.platform.tianquan.auth.starter.TianquanAuthProperties;
import top.egon.cola.platform.tianquan.auth.starter.TianquanCustomerClaimsVO;
import top.egon.cola.platform.tianquan.auth.starter.TianquanJwtAuthenticationConverter;
import top.egon.cola.platform.tianquan.auth.starter.TianquanJwtAuthenticationToken;
import top.egon.cola.platform.tianquan.auth.starter.TianquanVerifiedJwtVO;
import top.egon.cola.platform.tianquan.auth.starter.datascope.TianquanDataScopeContext;
import top.egon.cola.platform.tianquan.auth.starter.datascope.TianquanDataScopeProvider;
import top.egon.cola.platform.tianquan.auth.starter.datascope.TianquanMeDataScopeVO;
import top.egon.cola.tianshi.liesi.common.LiesiApiResponse;
import top.egon.cola.tianshi.liesi.common.LiesiLocale;
import top.egon.cola.tianshi.liesi.common.auth.CustomerPrincipal;
import top.egon.cola.tianshi.liesi.common.auth.ServicePrincipal;
import top.egon.cola.tianshi.liesi.common.auth.StaffPrincipal;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

@Slf4j
@Configuration(proxyBeanMethods = false)
@EnableWebSecurity
public class LiesiSecurityConfiguration {

    @Bean
    public SecurityFilterChain liesiSecurityFilterChain(
            HttpSecurity http,
            JwtDecoder tianquanJwtDecoder,
            TianquanJwtAuthenticationConverter tianquanJwtAuthenticationConverter,
            TianquanAuthProperties tianquanAuthProperties,
            ObjectProvider<TianquanDataScopeProvider> dataScopeProvider,
            ObjectMapper objectMapper
    ) throws Exception {
        AuthenticationEntryPoint entryPoint = (req, resp, e) -> writeJsonError(
                req, resp, objectMapper, 401,
                "缺少有效认证凭据或身份平面不匹配",
                "Missing valid credentials or authentication plane mismatch"
        );
        AccessDeniedHandler deniedHandler = (req, resp, e) -> writeJsonError(
                req, resp, objectMapper, 403,
                "无权访问该资源",
                "Access denied"
        );

        http
                .csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(sm -> sm.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        .dispatcherTypeMatchers(DispatcherType.ERROR, DispatcherType.FORWARD).permitAll()
                        .requestMatchers("/error", "/actuator/health/**", "/actuator/info", "/actuator/prometheus").permitAll()
                        .requestMatchers("/api/v1/liesi/app/**").hasRole("TQ_CUSTOMER")
                        .requestMatchers("/api/v1/liesi/admin/**").hasRole("TQ_WORKFORCE")
                        .requestMatchers("/api/v1/liesi/internal/**").hasRole("TQ_M2M")
                        .anyRequest().authenticated()
                )
                .oauth2ResourceServer(oauth2 -> oauth2
                        .authenticationEntryPoint(entryPoint)
                        .accessDeniedHandler(deniedHandler)
                        .jwt(jwt -> jwt
                                .decoder(tianquanJwtDecoder)
                                .jwtAuthenticationConverter(tianquanJwtAuthenticationConverter)
                        )
                )
                .addFilterAfter(
                        new LiesiActorAndDataScopeFilter(tianquanAuthProperties, dataScopeProvider, objectMapper),
                        BearerTokenAuthenticationFilter.class
                )
                .exceptionHandling(ex -> ex
                        .authenticationEntryPoint(entryPoint)
                        .accessDeniedHandler(deniedHandler)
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

    static final class LiesiActorAndDataScopeFilter extends OncePerRequestFilter {

        private final TianquanAuthProperties tianquanAuthProperties;
        private final ObjectProvider<TianquanDataScopeProvider> dataScopeProvider;
        private final ObjectMapper objectMapper;

        LiesiActorAndDataScopeFilter(
                TianquanAuthProperties tianquanAuthProperties,
                ObjectProvider<TianquanDataScopeProvider> dataScopeProvider,
                ObjectMapper objectMapper
        ) {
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
            Authentication currentAuth = SecurityContextHolder.getContext().getAuthentication();
            if (!(currentAuth instanceof TianquanJwtAuthenticationToken tqAuth)) {
                chain.doFilter(req, resp);
                return;
            }

            String path = resolvePath(req);
            TianquanVerifiedJwtVO verified = tqAuth.getVerifiedJwt();
            TianquanMeDataScopeVO dataScope = null;

            if (matchesPlane(path, "/api/v1/liesi/app")) {
                if (verified.kind() != TianquanVerifiedJwtVO.TokenKind.CUSTOMER_ACCESS || verified.customer() == null) {
                    SecurityContextHolder.clearContext();
                    writeJsonError(req, resp, objectMapper, 401,
                            "C 端接口拒绝企业职员或服务令牌",
                            "ToB staff or M2M tokens are rejected on C-end app endpoints");
                    return;
                }
                TianquanCustomerClaimsVO c = verified.customer();
                CustomerPrincipal customer = new CustomerPrincipal(
                        verified.tenantId() != null ? verified.tenantId() : 0L,
                        c.customerId(),
                        c.email(),
                        c.eduVerified(),
                        c.appCode(),
                        verified.channel(),
                        c.deviceId(),
                        verified.jti()
                );
                SecurityContextHolder.getContext().setAuthentication(
                        UsernamePasswordAuthenticationToken.authenticated(customer, tqAuth.getToken(), tqAuth.getAuthorities())
                );
            } else if (matchesPlane(path, "/api/v1/liesi/admin")) {
                if (verified.kind() != TianquanVerifiedJwtVO.TokenKind.USER_ACCESS) {
                    SecurityContextHolder.clearContext();
                    writeJsonError(req, resp, objectMapper, 401,
                            "运营管理面仅允许天权企业职员令牌访问",
                            "Admin endpoints require a Tianquan staff user access token");
                    return;
                }
                StaffPrincipal staff = new StaffPrincipal(
                        verified.tenantId() != null ? verified.tenantId() : 0L,
                        verified.tenantCode(),
                        verified.userId() != null ? verified.userId() : 0L,
                        verified.username(),
                        verified.superAdmin(),
                        verified.roles(),
                        verified.jti()
                );
                SecurityContextHolder.getContext().setAuthentication(
                        UsernamePasswordAuthenticationToken.authenticated(staff, tqAuth.getToken(), tqAuth.getAuthorities())
                );

                if (TianquanDataScopeContext.currentActor() == null
                        && tianquanAuthProperties.getDataScope().isEnabled()) {
                    TianquanDataScopeProvider provider = dataScopeProvider.getIfAvailable();
                    if (provider != null) {
                        String rawToken = tqAuth.getToken().getTokenValue();
                        String appCode = tianquanAuthProperties.getDataScope().getAppCode();
                        try {
                            dataScope = provider.load(rawToken, appCode).orElse(null);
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
            } else if (matchesPlane(path, "/api/v1/liesi/internal")) {
                if (verified.kind() != TianquanVerifiedJwtVO.TokenKind.SERVICE_ACCESS) {
                    SecurityContextHolder.clearContext();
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
                SecurityContextHolder.getContext().setAuthentication(
                        UsernamePasswordAuthenticationToken.authenticated(svc, tqAuth.getToken(), tqAuth.getAuthorities())
                );
            }

            if (dataScope != null) {
                try (TianquanDataScopeContext.ScopeToken ignored = TianquanDataScopeContext.openActor(dataScope)) {
                    chain.doFilter(req, resp);
                }
            } else {
                chain.doFilter(req, resp);
            }
        }

        private static boolean matchesPlane(String path, String prefix) {
            return path.equals(prefix) || path.startsWith(prefix + "/");
        }

        private static String resolvePath(HttpServletRequest req) {
            String servletPath = req.getServletPath();
            if (servletPath != null && !servletPath.isBlank()) {
                return servletPath;
            }
            String uri = req.getRequestURI();
            if (uri == null) {
                return "";
            }
            String contextPath = req.getContextPath();
            if (contextPath != null && !contextPath.isEmpty() && uri.startsWith(contextPath)) {
                return uri.substring(contextPath.length());
            }
            return uri;
        }
    }
}
