package org.awaydays.generaldataservice.service;

import feign.FeignException;

import lombok.RequiredArgsConstructor;

import org.awaydays.generaldataservice.component.ServiceCredentials;
import org.awaydays.generaldataservice.configuration.SetupProperties;
import org.awaydays.generaldataservice.external.KeycloakClient;
import org.springframework.core.annotation.Order;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Service;

import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ObjectNode;

import java.io.IOException;
import java.util.List;
import java.util.Map;

@Service
@Order(1)
@RequiredArgsConstructor
public class OAuthClientsStep implements SetupStep {
    private final KeycloakClient keycloakClient;
    private final ObjectMapper objectMapper;
    private final ServiceCredentials serviceCredentials;
    private final SetupProperties setupProperties;

    @Override
    public String name() {
        return "clients";
    }

    @Override
    public void execute() throws IOException {
        String bearer = serviceCredentials.masterBearer();
        registerClients(bearer);
        configureRealm(bearer);
        configureBrowser(bearer);
        grantUserManagementAccess(bearer);
        configureUserProfile(bearer);
    }

    private void registerClients(String bearer) throws IOException {
        ObjectNode realm;
        try (var input = new ClassPathResource("realm.json").getInputStream()) {
            realm = objectMapper.readValue(input, ObjectNode.class);
        }
        var clients = realm.required("clients");
        realm.remove("clients");
        createIfAbsent(() -> keycloakClient.createRealm(bearer, realm));
        for (var entry : clients) {
            var client = (ObjectNode) entry;
            switch (client.required("clientId").asString()) {
                case "admin-ui" -> {
                    client.putArray("redirectUris").add(setupProperties.adminOrigin() + "/*");
                    client.putArray("webOrigins").add(setupProperties.adminOrigin().toString());
                }
                case "general-data" -> client.put("secret", serviceCredentials.setupClientSecret());
                case "user-management" ->
                        client.put("secret", serviceCredentials.managementClientSecret());
                default ->
                        throw new IllegalStateException(
                                "Unknown application client in realm configuration");
            }
            createIfAbsent(() -> keycloakClient.createClient(bearer, client));
        }
    }

    private void configureRealm(String bearer) {
        String policy = "length(10) and maxLength(128)";
        if (setupProperties.preventPasswordReuse()) policy += " and passwordHistory(1)";
        if (setupProperties.passwordBlocklistEnabled()) policy += " and passwordBlacklist(blocked-passwords.txt)";
        keycloakClient.updateRealm(bearer, Map.of(
                "passwordPolicy", policy,
                "loginTheme", "away-days",
                "internationalizationEnabled", true,
                "supportedLocales", List.of("de", "en"),
                "defaultLocale", "de"));
    }

    private void createIfAbsent(Runnable create) {
        try {
            create.run();
        } catch (FeignException.Conflict alreadyExists) {
            return;
        }
    }

    private void configureBrowser(String bearer) {
        String browserId = clientId(bearer, "admin-ui");
        keycloakClient.updateClient(
                bearer,
                browserId,
                Map.of(
                        "clientId",
                        "admin-ui",
                        "redirectUris",
                        List.of(setupProperties.adminOrigin() + "/*"),
                        "webOrigins",
                        List.of(setupProperties.adminOrigin().toString())));
    }

    private void grantUserManagementAccess(String bearer) {
        String id = clientId(bearer, "user-management");
        String userId = keycloakClient.serviceAccount(bearer, id).id();
        String managementId = clientId(bearer, "realm-management");
        var role = keycloakClient.manageUsersRole(bearer, managementId);
        keycloakClient.assignRoles(bearer, userId, managementId, List.of(role));
        for (var scope : keycloakClient.scopes(bearer)) {
            if ("kc-admin-api".equals(scope.name())) keycloakClient.addScope(bearer, id, scope.id());
        }
    }

    private String clientId(String bearer, String name) {
        return keycloakClient.clients(bearer, name).stream()
                .filter(client -> name.equals(client.clientId()))
                .map(KeycloakClient.Client::id)
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("Missing Keycloak client " + name));
    }

    private void configureUserProfile(String bearer) {
        var profile = keycloakClient.profile(bearer);
        var attributes = profile.withArray("attributes");
        boolean hasAccountMarker = false;
        for (var node : attributes) {
            var attribute = (ObjectNode) node;
            switch (attribute.path("name").asString()) {
                case "firstName", "lastName", "email" -> attribute.remove("required");
                case "username" -> {
                    attribute.set(
                            "validations",
                            objectMapper.valueToTree(Map.of("length", Map.of("min", 1, "max", 255))));
                    attribute.set(
                            "permissions",
                            objectMapper.valueToTree(
                                    Map.of(
                                            "view",
                                            List.of("admin", "user"),
                                            "edit",
                                            List.of("admin"))));
                }
                case "awayDaysAccount" -> hasAccountMarker = true;
                default -> {}
            }
        }
        if (!hasAccountMarker) {
            attributes
                    .addObject()
                    .put("name", "awayDaysAccount")
                    .set(
                            "permissions",
                            objectMapper.valueToTree(
                                    Map.of("view", List.of("admin"), "edit", List.of("admin"))));
        }
        keycloakClient.updateProfile(bearer, profile);
    }
}
