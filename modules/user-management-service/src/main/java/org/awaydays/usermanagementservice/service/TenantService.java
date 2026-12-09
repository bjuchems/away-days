package org.awaydays.usermanagementservice.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import org.awaydays.commons.authorization.Privilege;
import org.awaydays.usermanagementservice.component.AccountSecurity;
import org.awaydays.usermanagementservice.model.Tenant;
import org.awaydays.usermanagementservice.repository.AccountRepository;
import org.awaydays.usermanagementservice.repository.TenantRepository;
import org.awaydays.usermanagementservice.repository.model.TenantEntity;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class TenantService {
    private static final String SYSTEM_NAME = "SYSTEM";

    private final AccountRepository accountRepository;
    private final AccountSecurity accountSecurity;
    private final TenantRepository tenantRepository;

    @PreAuthorize("@managementSecurity.hasPrivilege('MODIFY_TENANT_SETTINGS')")
    public List<Tenant> list() {
        log.info("Tenants listed");
        var actor = accountSecurity.currentManager();
        return actor.privileges().contains(Privilege.CREATE_DELETE_TENANTS)
                ? tenantRepository.findAllByOrderByNameAsc()
                : List.of(requireExisting(actor.profile().tenantId()));
    }

    @PreAuthorize("@managementSecurity.hasPrivilege('MODIFY_TENANT_SETTINGS', #id)")
    public Tenant get(UUID id) {
        return requireExisting(id);
    }

    @PreAuthorize("@managementSecurity.hasPrivilege('CREATE_DELETE_TENANTS')")
    public Tenant create(String name) {
        Tenant tenant = editableTenant(UUID.randomUUID(), name);
        tenantRepository.save(new TenantEntity(tenant));
        log.info("Tenant created {}", tenant.id());
        return tenant;
    }

    @PreAuthorize("@managementSecurity.isBootstrapClient()")
    public void ensureSystem() {
        if (!tenantRepository.existsById(Tenant.SYSTEM_ID)) {
            try {
                tenantRepository.save(new TenantEntity(new Tenant(Tenant.SYSTEM_ID, SYSTEM_NAME)));
            } catch (DataIntegrityViolationException conflict) {
                if (!tenantRepository.existsById(Tenant.SYSTEM_ID)) throw conflict;
            }
        }
        log.info("SYSTEM tenant ready");
    }

    @PreAuthorize("@managementSecurity.hasPrivilege('MODIFY_TENANT_SETTINGS', #id)")
    public Tenant rename(UUID id, String name) {
        Tenant tenant = editableTenant(id, name);
        if (tenantRepository.rename(id, name) == 0) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        log.info("Tenant edited {}", id);
        return tenant;
    }

    @PreAuthorize("@managementSecurity.hasPrivilege('CREATE_DELETE_TENANTS')")
    public void delete(UUID id) {
        protectSystem(id);
        if (accountRepository.existsByTenantIdOrPendingTenant(id, id))
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Tenant is referenced by an account");
        if (tenantRepository.delete(id) == 0) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        log.info("Tenant deleted {}", id);
    }

    Tenant requireExisting(UUID id) {
        log.info("Tenant requested {}", id);
        return tenantRepository.findTenantById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }

    private Tenant editableTenant(UUID id, String name) {
        protectSystem(id);
        if (SYSTEM_NAME.equals(name))
            throw new ResponseStatusException(HttpStatus.CONFLICT, "SYSTEM is a reserved tenant name");
        return new Tenant(id, name);
    }

    private void protectSystem(UUID id) {
        if (Tenant.SYSTEM_ID.equals(id))
            throw new ResponseStatusException(HttpStatus.CONFLICT, "SYSTEM is protected");
    }
}
