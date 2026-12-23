package ma.talenthub.identity.infra;

import com.nimbusds.jose.jwk.source.ImmutableSecret;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.List;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import ma.talenthub.identity.IntegrationClient;
import ma.talenthub.identity.domain.ApiKeyService;
import ma.talenthub.identity.domain.SecurityProperties;
import ma.talenthub.shared.audit.AuditTrail;
import ma.talenthub.shared.ratelimit.RateLimitFilter;
import ma.talenthub.shared.ratelimit.RateLimitProperties;
import ma.talenthub.shared.ratelimit.RateLimiter;
import ma.talenthub.shared.security.CurrentUser;
import ma.talenthub.shared.tenant.TenantBindingFilter;
import ma.talenthub.shared.tenant.TenantScope;
import ma.talenthub.shared.web.ProblemWriter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;
import org.springframework.security.oauth2.server.resource.web.BearerTokenResolver;
import org.springframework.security.oauth2.server.resource.web.DefaultBearerTokenResolver;
import org.springframework.security.oauth2.server.resource.web.authentication.BearerTokenAuthenticationFilter;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.intercept.AuthorizationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

@Configuration(proxyBeanMethods = false)
@EnableWebSecurity
@EnableMethodSecurity
class SecurityConfig {

    private static final Logger log = LoggerFactory.getLogger(SecurityConfig.class);

    /** Les partenaires s'authentifient par clé, sur leurs seules routes. */
    @Bean
    @Order(1)
    SecurityFilterChain integrationSecurity(HttpSecurity http, ProblemWriter problems, RateLimiter limiter,
            ApiKeyService keys, TenantScope tenantScope) throws Exception {
        http.securityMatcher("/api/v1/integrations/**")
                .csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth.anyRequest().hasRole(IntegrationClient.ROLE))
                .exceptionHandling(errors -> errors.authenticationEntryPoint(problems).accessDeniedHandler(problems))
                .addFilterBefore(new IntegrationAuthFilter(keys, tenantScope, limiter, problems),
                        AuthorizationFilter.class);
        return http.build();
    }

    @Bean
    @Order(2)
    SecurityFilterChain apiSecurity(HttpSecurity http, ProblemWriter problems, RateLimiter limiter,
            RateLimitProperties limits, AuditTrail audit) throws Exception {
        http.csrf(AbstractHttpConfigurer::disable) // API sans session : le jeton est envoyé explicitement
                .cors(Customizer.withDefaults())
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/api/v1/auth/**", "/api/v1/public/**", "/actuator/health/**",
                                "/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html", "/error")
                        .permitAll()
                        .requestMatchers("/api/v1/me").authenticated()
                        .requestMatchers("/api/v1/platform/**").hasRole("SERVICE_ADMIN")
                        .requestMatchers("/api/**").hasAnyRole("COMPANY_ADMIN", "RECRUITER", "HIRING_MANAGER")
                        .anyRequest().denyAll())
                .oauth2ResourceServer(oauth -> oauth
                        .bearerTokenResolver(bearerTokenResolver())
                        .jwt(jwt -> jwt.jwtAuthenticationConverter(authenticationConverter()))
                        .authenticationEntryPoint(problems)
                        .accessDeniedHandler(problems))
                .exceptionHandling(errors -> errors.authenticationEntryPoint(problems).accessDeniedHandler(problems))
                .addFilterAfter(new TenantBindingFilter(), BearerTokenAuthenticationFilter.class)
                .addFilterAfter(new RateLimitFilter(limiter, limits, problems), TenantBindingFilter.class)
                .addFilterAfter(new SupportAccessFilter(audit, problems), RateLimitFilter.class);
        return http.build();
    }

    /** Les routes publiques ignorent l'en-tête Authorization : un jeton expiré ne doit pas les bloquer. */
    private static BearerTokenResolver bearerTokenResolver() {
        DefaultBearerTokenResolver header = new DefaultBearerTokenResolver();
        return request -> {
            String path = request.getRequestURI().substring(request.getContextPath().length());
            boolean open = path.startsWith("/api/v1/auth/") || path.startsWith("/api/v1/public/");
            return open ? null : header.resolve(request);
        };
    }

    private static JwtAuthenticationConverter authenticationConverter() {
        JwtGrantedAuthoritiesConverter authorities = new JwtGrantedAuthoritiesConverter();
        authorities.setAuthoritiesClaimName(CurrentUser.ROLE_CLAIM);
        authorities.setAuthorityPrefix("ROLE_");
        JwtAuthenticationConverter converter = new JwtAuthenticationConverter();
        converter.setJwtGrantedAuthoritiesConverter(authorities);
        return converter;
    }

    @Bean
    SecretKey jwtKey(SecurityProperties properties, Environment environment) {
        byte[] secret;
        if (properties.jwtSecret() == null || properties.jwtSecret().isBlank()) {
            // Plusieurs instances de l'API doivent reconnaître les mêmes jetons.
            if (environment.acceptsProfiles(Profiles.of("prod"))) {
                throw new IllegalStateException("JWT_SECRET est obligatoire en production (32 caractères au moins)");
            }
            secret = new byte[32];
            new SecureRandom().nextBytes(secret);
            log.warn("JWT_SECRET absent : clé aléatoire générée, les sessions seront perdues au redémarrage");
        } else {
            secret = properties.jwtSecret().getBytes(StandardCharsets.UTF_8);
            // Refusé dès le démarrage plutôt qu'à la première connexion.
            if (secret.length < 32) {
                throw new IllegalStateException("JWT_SECRET trop court : 32 caractères au moins");
            }
        }
        return new SecretKeySpec(secret, "HmacSHA256");
    }

    @Bean
    JwtEncoder jwtEncoder(SecretKey jwtKey) {
        return new NimbusJwtEncoder(new ImmutableSecret<>(jwtKey));
    }

    @Bean
    JwtDecoder jwtDecoder(SecretKey jwtKey) {
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withSecretKey(jwtKey).macAlgorithm(MacAlgorithm.HS256).build();
        decoder.setJwtValidator(JwtValidators.createDefaultWithIssuer(SecurityProperties.ISSUER));
        return decoder;
    }

    @Bean
    PasswordEncoder passwordEncoder(SecurityProperties properties) {
        return new BCryptPasswordEncoder(properties.bcryptStrength() == 0 ? 12 : properties.bcryptStrength());
    }

    @Bean
    CorsConfigurationSource corsConfigurationSource(SecurityProperties properties) {
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        if (!properties.allowedOrigins().isEmpty()) {
            CorsConfiguration cors = new CorsConfiguration();
            cors.setAllowedOrigins(properties.allowedOrigins());
            cors.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE"));
            cors.setAllowedHeaders(List.of("Authorization", "Content-Type", "X-Requested-With", "Accept-Language"));
            cors.setExposedHeaders(List.of("Retry-After", "Content-Disposition"));
            cors.setAllowCredentials(true);
            source.registerCorsConfiguration("/api/**", cors);
        }
        return source;
    }
}
