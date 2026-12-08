package org.awaydays.generaldataservice.external;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;

@FeignClient(name = "user-management-service", url = "${setup.management-url}")
public interface UserManagementClient {
    enum Status {
        ABSENT,
        PENDING,
        READY,
        CONFLICT
    }

    record Credentials(String username, String password) {
        @Override
        public String toString() {
            return "Initial administrator credentials";
        }
    }

    @PutMapping("/internal/bootstrap/system")
    void ensureSystemTenant(@RequestHeader("Authorization") String bearer);

    @GetMapping("/internal/bootstrap/administrator")
    Status status(@RequestHeader("Authorization") String bearer, @RequestParam String username);

    @PutMapping("/internal/bootstrap/administrator")
    Status provision(
            @RequestHeader("Authorization") String bearer, @RequestBody Credentials credentials);
}
