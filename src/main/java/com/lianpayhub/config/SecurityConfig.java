package com.lianpayhub.config;

import com.lianpayhub.security.AdminIpWhitelistFilter;
import com.lianpayhub.security.AdminJwtAuthenticationFilter;
import com.lianpayhub.security.AdminOperationLogFilter;
import com.lianpayhub.security.AdminPasswordPolicyFilter;
import com.lianpayhub.security.AppUserJwtAuthenticationFilter;
import com.lianpayhub.security.ApiAppAuthenticationFilter;
import com.lianpayhub.security.JsonAccessDeniedHandler;
import com.lianpayhub.security.JsonAuthenticationEntryPoint;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

@Configuration
@EnableWebSecurity
public class SecurityConfig {

    private final AdminIpWhitelistFilter adminIpWhitelistFilter;
    private final AdminJwtAuthenticationFilter adminJwtAuthenticationFilter;
    private final AppUserJwtAuthenticationFilter appUserJwtAuthenticationFilter;
    private final AdminOperationLogFilter adminOperationLogFilter;
    private final AdminPasswordPolicyFilter adminPasswordPolicyFilter;
    private final ApiAppAuthenticationFilter apiAppAuthenticationFilter;
    private final JsonAuthenticationEntryPoint authenticationEntryPoint;
    private final JsonAccessDeniedHandler accessDeniedHandler;
    private final String corsAllowedOriginPatterns;

    public SecurityConfig(AdminIpWhitelistFilter adminIpWhitelistFilter,
                          AdminJwtAuthenticationFilter adminJwtAuthenticationFilter,
                          AppUserJwtAuthenticationFilter appUserJwtAuthenticationFilter,
                          AdminOperationLogFilter adminOperationLogFilter,
                          AdminPasswordPolicyFilter adminPasswordPolicyFilter,
                          ApiAppAuthenticationFilter apiAppAuthenticationFilter,
                          JsonAuthenticationEntryPoint authenticationEntryPoint,
                          JsonAccessDeniedHandler accessDeniedHandler,
                          @Value("${lianpayhub.security.cors-allowed-origin-patterns:*}") String corsAllowedOriginPatterns) {
        this.adminIpWhitelistFilter = adminIpWhitelistFilter;
        this.adminJwtAuthenticationFilter = adminJwtAuthenticationFilter;
        this.appUserJwtAuthenticationFilter = appUserJwtAuthenticationFilter;
        this.adminOperationLogFilter = adminOperationLogFilter;
        this.adminPasswordPolicyFilter = adminPasswordPolicyFilter;
        this.apiAppAuthenticationFilter = apiAppAuthenticationFilter;
        this.authenticationEntryPoint = authenticationEntryPoint;
        this.accessDeniedHandler = accessDeniedHandler;
        this.corsAllowedOriginPatterns = corsAllowedOriginPatterns;
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http.csrf(csrf -> csrf.disable())
                .cors(cors -> cors.configurationSource(corsConfigurationSource()))
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                .requestMatchers(HttpMethod.OPTIONS, "/**").permitAll()
                .requestMatchers(HttpMethod.POST, "/admin/api/auth/login").permitAll()
                .requestMatchers(HttpMethod.GET,
                        "/admin",
                        "/admin/",
                        AdminPageRoutes.TAB,
                        AdminPageRoutes.TAB + "/",
                        "/actuator/health",
                        "/actuator/info",
                        "/swagger-ui/**",
                        "/swagger-ui.html",
                        "/v3/api-docs/**",
                        "/console/**",
                        "/admin-ui/**"
                ).permitAll()
                .requestMatchers(HttpMethod.GET, "/admin/api/auth/me").hasRole("ADMIN")
                .requestMatchers(HttpMethod.POST, "/admin/api/admin-users/me/change-password").hasRole("ADMIN")
                .requestMatchers("/admin/api/admin-users/**", "/admin/api/exports/admin-users",
                        "/admin/api/configuration-transfer/**").hasRole("SUPER_ADMIN")
                .requestMatchers("/admin/api/website/**").hasAnyRole("SUPER_ADMIN", "WEBSITE_ADMIN")
                .requestMatchers("/admin/api/**").hasAnyRole("SUPER_ADMIN", "BACKEND_ADMIN")
                .requestMatchers("/admin/**").denyAll()
                .requestMatchers("/mcp/website").permitAll()
                // These routes use app, device, refresh-token or payment-provider checks.
                .requestMatchers(HttpMethod.GET, "/api/ai/models", "/api/ai/platforms", "/v1/models",
                        "/api/site/v1/site", "/api/site/v1/products", "/api/site/v1/products/*",
                        "/api/site/v1/articles", "/api/site/v1/articles/*", "/api/site/v1/pages", "/api/site/v1/pages/*",
                        "/api/member/status", "/api/packages", "/api/search", "/api/adapter/status",
                        "/api/payment/orders/*").permitAll()
                .requestMatchers(HttpMethod.POST, "/api/site/v1/events", "/api/site/v1/leads", "/api/adapter/report",
                        "/api/auth/send-code", "/api/auth/login", "/api/auth/password-login",
                        "/api/auth/password/reset", "/api/auth/refresh", "/api/auth/logout",
                        "/api/device/register", "/api/device/launch", "/api/captcha/challenge",
                        "/api/captcha/verify", "/api/payment/create-order", "/api/payment/notify/*",
                        "/api/payment/dev/mark-paid").permitAll()
                .requestMatchers("/api/sync/**", "/api/user/**", "/api/configs/**",
                        "/api/auth/logout-all", "/api/auth/logout-device",
                        "/api/ai/**", "/api/purchase/**").hasRole("USER")
                .requestMatchers("/api/**", "/v1/**", "/actuator/**").denyAll()
                .requestMatchers(HttpMethod.POST, "/public/purchase-orders", "/public/account-purchase/orders",
                        "/public/account-purchase/checkout", "/public/account-purchase/orders/*/report-payment",
                        "/public/account-purchase/orders/*/cancel").permitAll()
                .requestMatchers(HttpMethod.GET, "/public/purchase-pages/*", "/public/purchase-orders/*",
                        "/public/account-purchase", "/public/account-purchase/orders",
                        "/public/account-purchase/orders/*", "/public/account-purchase/orders/*/payment",
                        "/public/account-purchase/point-balances", "/files/private/*").permitAll()
                .requestMatchers("/public/**", "/files/private/**", "/files/sync/**", "/mcp/**").denyAll()
                // Preserve static resources and legacy GET redirects, never expose an unclassified write.
                .requestMatchers(HttpMethod.GET, "/**").permitAll()
                .requestMatchers(HttpMethod.HEAD, "/**").permitAll()
                .anyRequest().denyAll())
                .exceptionHandling(errors -> errors
                        .authenticationEntryPoint(authenticationEntryPoint)
                        .accessDeniedHandler(accessDeniedHandler))
                .addFilterBefore(adminIpWhitelistFilter, UsernamePasswordAuthenticationFilter.class)
                .addFilterAfter(adminJwtAuthenticationFilter, AdminIpWhitelistFilter.class)
                .addFilterAfter(adminPasswordPolicyFilter, AdminJwtAuthenticationFilter.class)
                .addFilterAfter(appUserJwtAuthenticationFilter, AdminPasswordPolicyFilter.class)
                .addFilterAfter(apiAppAuthenticationFilter, AppUserJwtAuthenticationFilter.class)
                .addFilterAfter(adminOperationLogFilter, AdminJwtAuthenticationFilter.class);
        return http.build();
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration configuration = new CorsConfiguration();
        configuration.setAllowedOriginPatterns(splitCsv(corsAllowedOriginPatterns));
        configuration.setAllowedMethods(Arrays.asList("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        configuration.setAllowedHeaders(Arrays.asList("*"));
        configuration.setExposedHeaders(Arrays.asList("Authorization", "Content-Disposition"));
        configuration.setAllowCredentials(true);
        configuration.setMaxAge(3600L);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", configuration);
        return source;
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public UserDetailsService userDetailsService() {
        return username -> {
            throw new UsernameNotFoundException(username);
        };
    }

    private List<String> splitCsv(String value) {
        return Arrays.stream(value.split(","))
                .map(String::trim)
                .filter(item -> !item.isEmpty())
                .collect(Collectors.toList());
    }
}
