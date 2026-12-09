package org.awaydays.usermanagementservice.external;

import org.awaydays.commons.identity.AccessToken;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@FeignClient(name = "keycloak", url = "${KEYCLOAK_URL}")
public interface KeycloakClient {
    record User(UUID id, Map<String, List<String>> attributes) {}

    @PostMapping(
            value = "/realms/away-days/protocol/openid-connect/token",
            consumes = "application/x-www-form-urlencoded")
    AccessToken token(@RequestBody MultiValueMap<String, String> form);

    @GetMapping("/admin/realms/away-days/users?exact=true&briefRepresentation=false")
    List<User> find(
            @RequestHeader("Authorization") String bearer,
            @RequestParam("username") String username);

    @PostMapping("/admin/realms/away-days/users")
    void create(
            @RequestHeader("Authorization") String bearer, @RequestBody Map<String, Object> user);

    @PutMapping("/admin/realms/away-days/users/{id}")
    void edit(
            @RequestHeader("Authorization") String bearer,
            @PathVariable UUID id,
            @RequestBody Map<String, Object> user);

    @DeleteMapping("/admin/realms/away-days/users/{id}")
    void delete(@RequestHeader("Authorization") String bearer, @PathVariable UUID id);
}
