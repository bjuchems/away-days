package org.awaydays.usermanagementservice.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import org.awaydays.usermanagementservice.model.Tenant;
import org.awaydays.usermanagementservice.repository.TenantRepository;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class TenantService {
    private final TenantRepository tenants;

    public List<Tenant> list() {
        log.info("Tenants listed");
        return tenants.list();
    }

    public Tenant get(UUID id) {
        log.info("Tenant requested {}", id);
        return tenants.find(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }

    public Tenant create(String name) {
        Tenant tenant = new Tenant(UUID.randomUUID(), name);
        tenants.create(tenant);
        log.info("Tenant created {}", tenant.id());
        return tenant;
    }

    public void ensureSystem() {
        if (tenants.find(Tenant.SYSTEM_ID).isEmpty()) {
            try {
                tenants.create(new Tenant(Tenant.SYSTEM_ID, "SYSTEM"));
            } catch (DuplicateKeyException conflict) {
                if (tenants.find(Tenant.SYSTEM_ID).isEmpty()) throw conflict;
            }
        }
        log.info("SYSTEM tenant ready");
    }

    public Tenant rename(UUID id, String name) {
        protectSystem(id);
        Tenant tenant = new Tenant(id, name);
        if (tenants.rename(tenant) == 0) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        log.info("Tenant edited {}", id);
        return tenant;
    }

    public void delete(UUID id) {
        protectSystem(id);
        if (tenants.delete(id) == 0) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        log.info("Tenant deleted {}", id);
    }

    private void protectSystem(UUID id) {
        if (Tenant.SYSTEM_ID.equals(id))
            throw new ResponseStatusException(HttpStatus.CONFLICT, "SYSTEM is protected");
    }
}
