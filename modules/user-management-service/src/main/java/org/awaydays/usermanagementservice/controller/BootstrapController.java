package org.awaydays.usermanagementservice.controller;

import jakarta.validation.Valid;

import lombok.RequiredArgsConstructor;

import org.awaydays.commons.bootstrap.BootstrapCredentials;
import org.awaydays.commons.bootstrap.BootstrapStatus;
import org.awaydays.usermanagementservice.service.AccountService;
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
    private final AccountService accountService;
    private final TenantService tenantService;

    @PutMapping("/system")
    public void system() {
        tenantService.ensureSystem();
    }

    @GetMapping("/administrator")
    public BootstrapStatus status(@RequestParam String username) {
        return accountService.status(username);
    }

    @PutMapping("/administrator")
    public BootstrapStatus create(@Valid @RequestBody BootstrapCredentials request) {
        return accountService.bootstrap(request.username(), request.password());
    }
}
