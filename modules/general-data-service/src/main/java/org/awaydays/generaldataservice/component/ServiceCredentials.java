package org.awaydays.generaldataservice.component;

import lombok.RequiredArgsConstructor;

import org.awaydays.generaldataservice.external.KeycloakClient;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;

@Component
@RequiredArgsConstructor
public class ServiceCredentials {
    private final Environment environment;
    private final KeycloakClient keycloak;

    public String masterBearer() {
        return bearer("master", "away-days-setup", secret("setup_client_secret"));
    }

    public String applicationBearer() {
        return bearer("away-days", "general-data", setupClientSecret());
    }

    public String setupClientSecret() {
        return secret("general_data_client_secret");
    }

    public String managementClientSecret() {
        return secret("identity_client_secret");
    }

    private String secret(String name) {
        return environment.getRequiredProperty(name).stripTrailing();
    }

    private String bearer(String realm, String clientId, String secret) {
        var form = new LinkedMultiValueMap<String, String>();
        form.add("grant_type", "client_credentials");
        form.add("client_id", clientId);
        form.add("client_secret", secret);
        return "Bearer " + keycloak.token(realm, form).accessToken();
    }
}
