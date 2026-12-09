package org.awaydays.usermanagementservice.component;

import feign.FeignException;

import org.awaydays.usermanagementservice.external.KeycloakClient;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

@Component
public class IdentityDirectory {
    private final KeycloakClient keycloakClient;
    private final String secret;

    public IdentityDirectory(
            KeycloakClient keycloakClient, @Value("${identity_client_secret}") String secret) {
        this.keycloakClient = keycloakClient;
        this.secret = secret;
    }

    public Optional<KeycloakClient.User> find(String username) {
        return keycloakClient.find(token(), username).stream().findFirst();
    }

    public UUID provision(UUID account, String username, String password, boolean temporaryPassword) {
        String bearer = token();
        var marker = List.of(account.toString());
        var credential = Map.of("type", "password", "value", password, "temporary", temporaryPassword);
        var identity =
                Map.<String, Object>of(
                        "username",
                        username,
                        "enabled",
                        true,
                        "attributes",
                        Map.of("awayDaysAccount", marker),
                        "credentials",
                        List.of(credential));
        try {
            keycloakClient.create(bearer, identity);
        } catch (FeignException.BadRequest rejected) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Identity rejected");
        } catch (FeignException.Conflict existing) {
            return resolve(bearer, username, marker);
        }
        return resolve(bearer, username, marker);
    }

    public void rename(UUID subject, String username) {
        keycloakClient.edit(token(), subject, Map.of("username", username));
    }

    public void delete(UUID subject) {
        String bearer = token();
        try {
            keycloakClient.delete(bearer, subject);
        } catch (FeignException.NotFound alreadyDeleted) {
            return;
        }
    }

    private UUID resolve(String bearer, String username, List<String> marker) {
        var user =
                keycloakClient.find(bearer, username).stream()
                        .findFirst()
                        .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_GATEWAY));
        if (user.attributes() == null || !marker.equals(user.attributes().get("awayDaysAccount"))) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT, "Username already belongs to another identity");
        }
        return user.id();
    }

    private String token() {
        var form = new LinkedMultiValueMap<String, String>();
        form.add("grant_type", "client_credentials");
        form.add("client_id", "user-management");
        form.add("client_secret", secret);
        return keycloakClient.token(form).bearer();
    }
}
