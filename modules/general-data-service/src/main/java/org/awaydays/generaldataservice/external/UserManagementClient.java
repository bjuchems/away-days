package org.awaydays.generaldataservice.external;

import org.awaydays.commons.bootstrap.BootstrapCredentials;
import org.awaydays.commons.bootstrap.BootstrapStatus;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;

@FeignClient(name = "user-management-service", url = "${setup.management-url}")
public interface UserManagementClient {
    @PutMapping("/internal/bootstrap/system")
    void ensureSystemTenant(@RequestHeader("Authorization") String bearer);

    @GetMapping("/internal/bootstrap/administrator")
    BootstrapStatus status(@RequestHeader("Authorization") String bearer, @RequestParam String username);

    @PutMapping("/internal/bootstrap/administrator")
    BootstrapStatus provision(
            @RequestHeader("Authorization") String bearer, @RequestBody BootstrapCredentials credentials);
}
