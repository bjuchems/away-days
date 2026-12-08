package org.awaydays.usermanagementservice.configuration;

import jakarta.servlet.DispatcherType;

import org.awaydays.usermanagementservice.repository.AccountRepository;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.authorization.AuthorizationDecision;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.security.web.SecurityFilterChain;

import java.util.UUID;

@Configuration
public class ApiSecurity {
    @Bean
    SecurityFilterChain api(HttpSecurity http, AccountRepository accounts) throws Exception {
        return http.csrf(csrf -> csrf.disable())
                .sessionManagement(
                        sessions -> sessions.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(
                        requests ->
                                requests.dispatcherTypeMatchers(DispatcherType.ERROR)
                                        .permitAll()
                                        .requestMatchers("/actuator/health")
                                        .permitAll()
                                        .requestMatchers("/internal/bootstrap/**")
                                        .access(
                                                (auth, request) ->
                                                        new AuthorizationDecision(
                                                                client(auth.get(), "general-data")))
                                        .requestMatchers("/api/**")
                                        .access(
                                                (auth, request) ->
                                                        new AuthorizationDecision(
                                                                isAdministrator(
                                                                        auth.get(), accounts)))
                                        .anyRequest()
                                        .denyAll())
                .oauth2ResourceServer(resource -> resource.jwt(Customizer.withDefaults()))
                .build();
    }

    private boolean isAdministrator(Authentication auth, AccountRepository accounts) {
        if (!client(auth, "admin-ui")) return false;
        try {
            return accounts.administrator(UUID.fromString(auth.getName())).isPresent();
        } catch (IllegalArgumentException invalidSubject) {
            return false;
        }
    }

    private boolean client(Authentication auth, String expected) {
        return auth instanceof JwtAuthenticationToken token
                && token.getToken().getExpiresAt() != null
                && expected.equals(token.getToken().getClaimAsString("azp"));
    }
}
