package org.awaydays.commons.identity;

import com.fasterxml.jackson.annotation.JsonProperty;

public record AccessToken(@JsonProperty("access_token") String accessToken) {
    public String bearer() {
        if (accessToken == null || accessToken.isBlank()) {
            throw new IllegalStateException("Missing access token");
        }
        return "Bearer " + accessToken;
    }

    @Override
    public String toString() {
        return "Keycloak token";
    }
}
