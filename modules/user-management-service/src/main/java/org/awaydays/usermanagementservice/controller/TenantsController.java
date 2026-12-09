package org.awaydays.usermanagementservice.controller;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import lombok.RequiredArgsConstructor;

import org.awaydays.usermanagementservice.model.Tenant;
import org.awaydays.usermanagementservice.service.TenantService;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/tenants")
@RequiredArgsConstructor
public class TenantsController {
    private final TenantService tenantService;

    public record Name(@NotBlank @Size(max = 255) String name) {}

    @GetMapping
    public List<Tenant> list() {
        return tenantService.list();
    }

    @GetMapping("/{id}")
    public Tenant get(@PathVariable UUID id) {
        return tenantService.get(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public Tenant create(@Valid @RequestBody Name request) {
        return tenantService.create(request.name());
    }

    @PutMapping("/{id}")
    public Tenant edit(
            @PathVariable UUID id,
            @Valid @RequestBody Name request) {
        return tenantService.rename(id, request.name());
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable UUID id) {
        tenantService.delete(id);
    }
}
