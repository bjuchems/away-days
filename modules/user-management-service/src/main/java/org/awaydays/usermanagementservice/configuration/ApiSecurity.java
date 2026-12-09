package org.awaydays.usermanagementservice.configuration;

import jakarta.servlet.DispatcherType;

import org.awaydays.commons.authorization.ManagementSecurity;
import org.awaydays.usermanagementservice.repository.AccountRepository;
import org.awaydays.usermanagementservice.repository.model.AccountEntity;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.authorization.AuthorizationDecision;
import org.springframework.security.authorization.AuthorizationManager;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.intercept.RequestAuthorizationContext;

@Configuration
@EnableMethodSecurity
public class ApiSecurity {
    @Bean
    ManagementSecurity managementSecurity(AccountRepository accountRepository) {
        return new ManagementSecurity(
                ManagementSecurity.ADMIN_UI,
                subject -> accountRepository.activeBySubject(subject).map(AccountEntity::getProfile));
    }

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity httpSecurity) throws Exception {
        return httpSecurity.csrf(csrf -> csrf.disable())
                .sessionManagement(
                        sessions -> sessions.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(
                        requests ->
                                requests.dispatcherTypeMatchers(DispatcherType.ERROR)
                                        .permitAll()
                                        .requestMatchers("/actuator/health")
                                        .permitAll()
                                        .requestMatchers("/internal/bootstrap/**")
                                        .access(client(ManagementSecurity.GENERAL_DATA))
                                        .requestMatchers("/api/**")
                                        .access(client(ManagementSecurity.ADMIN_UI))
                                        .anyRequest()
                                        .denyAll())
                .oauth2ResourceServer(resource -> resource.jwt(Customizer.withDefaults()))
                .build();
    }

    private AuthorizationManager<RequestAuthorizationContext> client(String expected) {
        return (auth, request) ->
                new AuthorizationDecision(ManagementSecurity.isClient(auth.get(), expected));
    }
}
