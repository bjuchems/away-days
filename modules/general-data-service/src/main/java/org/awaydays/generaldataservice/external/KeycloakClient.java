package org.awaydays.generaldataservice.external;

import com.fasterxml.jackson.annotation.JsonProperty;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ObjectNode;

import java.util.List;
import java.util.Map;

@FeignClient(name = "keycloak", url = "${setup.keycloak-url}")
public interface KeycloakClient {
    record Token(@JsonProperty("access_token") String accessToken) {
        @Override
        public String toString() {
            return "Keycloak token";
        }
    }

    record Client(String id, String clientId) {}

    record Resource(String id, String name) {}

    @PostMapping(
            value = "/realms/{realm}/protocol/openid-connect/token",
            consumes = "application/x-www-form-urlencoded")
    Token token(@PathVariable String realm, @RequestBody MultiValueMap<String, String> form);

    @PostMapping("/admin/realms")
    void createRealm(@RequestHeader("Authorization") String bearer, @RequestBody ObjectNode realm);

    @PutMapping("/admin/realms/away-days")
    void updateRealm(@RequestHeader("Authorization") String bearer, @RequestBody Map<String, Object> settings);

    @PostMapping("/admin/realms/away-days/clients")
    void createClient(
            @RequestHeader("Authorization") String bearer, @RequestBody ObjectNode client);

    @GetMapping("/admin/realms/away-days/clients")
    List<Client> clients(
            @RequestHeader("Authorization") String bearer, @RequestParam String clientId);

    @PutMapping("/admin/realms/away-days/clients/{id}")
    void updateClient(
            @RequestHeader("Authorization") String bearer,
            @PathVariable String id,
            @RequestBody Map<String, Object> client);

    @GetMapping("/admin/realms/away-days/clients/{id}/service-account-user")
    Resource serviceAccount(@RequestHeader("Authorization") String bearer, @PathVariable String id);

    @GetMapping("/admin/realms/away-days/clients/{id}/roles/manage-users")
    JsonNode manageUsersRole(
            @RequestHeader("Authorization") String bearer, @PathVariable String id);

    @PostMapping("/admin/realms/away-days/users/{userId}/role-mappings/clients/{clientId}")
    void assignRoles(
            @RequestHeader("Authorization") String bearer,
            @PathVariable String userId,
            @PathVariable String clientId,
            @RequestBody List<JsonNode> roles);

    @GetMapping("/admin/realms/away-days/client-scopes")
    List<Resource> scopes(@RequestHeader("Authorization") String bearer);

    @PutMapping("/admin/realms/away-days/clients/{clientId}/default-client-scopes/{scopeId}")
    void addScope(
            @RequestHeader("Authorization") String bearer,
            @PathVariable String clientId,
            @PathVariable String scopeId);

    @GetMapping("/admin/realms/away-days/users/profile")
    ObjectNode profile(@RequestHeader("Authorization") String bearer);

    @PutMapping("/admin/realms/away-days/users/profile")
    void updateProfile(
            @RequestHeader("Authorization") String bearer, @RequestBody ObjectNode profile);
}
