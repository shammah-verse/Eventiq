package com.eventiq.backend.config;

import com.eventiq.backend.auth.security.JwtAuthenticationFilter;
import org.springframework.boot.autoconfigure.security.servlet.PathRequest;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

/**
 * Wires Spring Security 6 for a stateless, JWT-authenticated REST API.
 *
 * Key decisions:
 *  - CSRF disabled: irrelevant for a token-based API with no cookie-based
 *    session auth (Section 3 refresh tokens are sent in the request body,
 *    not as an auth cookie, in this iteration).
 *  - Stateless sessions: no HttpSession is ever created; every request must
 *    carry a valid access token.
 *  - {@link BCryptPasswordEncoder} strength 12, per Section 3.
 *  - {@link JwtAuthenticationFilter} is inserted before
 *    {@link UsernamePasswordAuthenticationFilter}. It is also disabled from
 *    Spring Boot's automatic generic-filter registration below — without
 *    that, a @Component-annotated Filter gets registered twice: once by
 *    Boot's ServletContextInitializerBeans as a bare servlet filter, and
 *    once here inside the actual Spring Security chain — running the JWT
 *    check on every request twice.
 */
@Configuration
@EnableMethodSecurity
public class SecurityConfig {

    private static final String[] PUBLIC_ENDPOINTS = {
            "/api/v1/auth/**",
            "/api/v1/health",
            "/api/v1/search/**",
            "/api/v1/event-types",
            "/api/v1/event-types/**",
            "/api/v1/payments/mpesa/**",
            "/swagger-ui.html",
            "/swagger-ui/**",
            "/api-docs/**",
            "/api-docs"
    };

    @Bean
    public BCryptPasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder(12);
    }

    @Bean
    public AuthenticationManager authenticationManager(AuthenticationConfiguration config) throws Exception {
        return config.getAuthenticationManager();
    }

    @Bean
    public SecurityFilterChain securityFilterChain(
            HttpSecurity http,
            UrlBasedCorsConfigurationSource corsConfigurationSource,
            JwtAuthenticationFilter jwtAuthenticationFilter
    ) throws Exception {
        http
                .cors(cors -> cors.configurationSource(corsConfigurationSource))
                .csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(PUBLIC_ENDPOINTS).permitAll()
                        .requestMatchers(PathRequest.toStaticResources().atCommonLocations()).permitAll()
                        .requestMatchers("/actuator/health").permitAll()
                        .anyRequest().authenticated())
                .addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class);

        return http.build();
    }

    /**
     * Prevents Spring Boot from also registering {@link JwtAuthenticationFilter}
     * as a standalone servlet filter outside the Spring Security chain — see
     * class-level Javadoc. The filter still runs, exactly once, via the
     * {@code addFilterBefore} wiring above.
     */
    @Bean
    public FilterRegistrationBean<JwtAuthenticationFilter> disableAutoRegistrationOfJwtFilter(
            JwtAuthenticationFilter jwtAuthenticationFilter) {
        FilterRegistrationBean<JwtAuthenticationFilter> registrationBean =
                new FilterRegistrationBean<>(jwtAuthenticationFilter);
        registrationBean.setEnabled(false);
        return registrationBean;
    }
}
