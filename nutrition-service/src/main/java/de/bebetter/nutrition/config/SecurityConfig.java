package de.bebetter.nutrition.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletResponse;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.util.List;
import java.util.Map;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import de.bebetter.nutrition.profile.BackendTokenCheck;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

/**
 * Der Dienst hat keinen eigenen Login: Er prüft das JWT, das das Haupt-Backend ausstellt
 * (HS256, gleicher JWT_SECRET, Aussteller "bebetter", Rolle USER).
 * Ob ein Token noch gilt (abgemeldet, Konto gelöscht, Passwort geändert), fragt der Dienst beim Haupt-Backend
 * nach (BackendTokenCheck, 60 Sekunden zwischengespeichert).
 */
@Configuration
public class SecurityConfig {

    static final String ISSUER = "bebetter";
    private static final ObjectMapper JSON = new ObjectMapper();

    @Bean
    Clock clock(NutritionProperties props) {
        return Clock.system(props.zone());
    }

    @Bean
    JwtDecoder jwtDecoder(@Value("${JWT_SECRET}") String secret, BackendTokenCheck tokenCheck) {
        byte[] bytes = secret.getBytes(StandardCharsets.UTF_8);
        if (bytes.length < 32) throw new IllegalStateException("JWT_SECRET must be at least 32 bytes long");
        SecretKey key = new SecretKeySpec(bytes, "HmacSHA256");
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withSecretKey(key).macAlgorithm(MacAlgorithm.HS256).build();
        // Signatur, Ablauf und Aussteller prüfen, dann beim Backend: abgemeldet, Konto gelöscht, Passwort geändert?
        OAuth2TokenValidator<Jwt> active = jwt -> tokenCheck.isActive(jwt)
                ? OAuth2TokenValidatorResult.success()
                : OAuth2TokenValidatorResult.failure(new OAuth2Error("invalid_token"));
        decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(
                JwtValidators.createDefaultWithIssuer(ISSUER), active));
        return decoder;
    }

    @Bean
    JwtAuthenticationConverter jwtAuthenticationConverter() {
        JwtGrantedAuthoritiesConverter roles = new JwtGrantedAuthoritiesConverter();
        roles.setAuthoritiesClaimName("role");
        roles.setAuthorityPrefix("ROLE_");
        JwtAuthenticationConverter converter = new JwtAuthenticationConverter();
        converter.setJwtGrantedAuthoritiesConverter(roles);
        return converter;
    }

    /** Interne Schnittstelle für das Admin-Dashboard: nur mit Schlüssel vom Haupt-Backend. */
    @Bean
    @org.springframework.core.annotation.Order(1)
    SecurityFilterChain internal(HttpSecurity http, @Value("${JWT_SECRET}") String secret) throws Exception {
        http.securityMatcher("/nutrition/internal/**")
                .csrf(csrf -> csrf.disable())
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .addFilterBefore(new de.bebetter.nutrition.web.AdminKeyFilter(secret),
                        org.springframework.security.web.authentication.AnonymousAuthenticationFilter.class)
                .authorizeHttpRequests(auth -> auth.anyRequest().hasRole("INTERNAL"))
                .exceptionHandling(e -> e
                        .authenticationEntryPoint(invalidToken())
                        .accessDeniedHandler(accessDenied()));
        return http.build();
    }

    @Bean
    @org.springframework.core.annotation.Order(2)
    SecurityFilterChain api(HttpSecurity http, JwtAuthenticationConverter converter) throws Exception {
        http.csrf(csrf -> csrf.disable())
                .cors(Customizer.withDefaults())
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(HttpMethod.OPTIONS, "/**").permitAll()
                        .requestMatchers(HttpMethod.GET, "/nutrition/health", "/nutrition/images/*").permitAll()
                        .requestMatchers("/error").permitAll()
                        .requestMatchers("/nutrition/**").hasRole("USER")
                        .anyRequest().denyAll())
                .oauth2ResourceServer(oauth -> oauth
                        .jwt(jwt -> jwt.jwtAuthenticationConverter(converter))
                        .authenticationEntryPoint(invalidToken())
                        .accessDeniedHandler(accessDenied()))
                .exceptionHandling(e -> e
                        .authenticationEntryPoint(invalidToken())
                        .accessDeniedHandler(accessDenied()));
        return http.build();
    }

    @Bean
    CorsConfigurationSource corsConfigurationSource(NutritionProperties props) {
        CorsConfiguration config = new CorsConfiguration();
        config.setAllowedOrigins(List.of(props.frontendUrl()));
        config.setAllowedMethods(List.of("GET", "POST", "PUT", "DELETE", "OPTIONS"));
        config.setAllowedHeaders(List.of("Authorization", "Content-Type"));
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", config);
        return source;
    }

    // Gleiche Antworten wie das Haupt-Backend, damit das Frontend sie gleich behandelt
    private static AuthenticationEntryPoint invalidToken() {
        return (request, response, exception) -> write(response, "Token is wrong.");
    }

    private static AccessDeniedHandler accessDenied() {
        return (request, response, exception) -> write(response, "Access denied.");
    }

    private static void write(HttpServletResponse response, String message) throws java.io.IOException {
        response.setStatus(HttpServletResponse.SC_BAD_REQUEST);
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding("UTF-8");
        response.getWriter().write(JSON.writeValueAsString(Map.of("message", message)));
    }
}
