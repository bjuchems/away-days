package org.awaydays.usermanagementservice.controller;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;

import lombok.RequiredArgsConstructor;

import org.awaydays.usermanagementservice.service.AccountService;
import org.awaydays.usermanagementservice.service.AccountService.BootstrapStatus;
import org.awaydays.usermanagementservice.service.TenantService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/internal/bootstrap")
@RequiredArgsConstructor
public class BootstrapController {
    private final AccountService accounts;
    private final TenantService tenants;

    public record Credentials(
            @NotBlank @Size(max = 255) String username, @NotEmpty String password) {
        @Override
        public String toString() {
            return "Initial administrator credentials";
        }
    }

    @PutMapping("/system")
    public void system() {
        tenants.ensureSystem();
    }

    @GetMapping("/administrator")
    public BootstrapStatus status(@RequestParam String username) {
        return accounts.status(username);
    }

    @PutMapping("/administrator")
    public BootstrapStatus create(@Valid @RequestBody Credentials request) {
        return accounts.bootstrap(request.username(), request.password());
    }
}
