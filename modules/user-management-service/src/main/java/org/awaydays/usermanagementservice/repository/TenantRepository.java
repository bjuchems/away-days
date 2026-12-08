package org.awaydays.usermanagementservice.repository;

import lombok.RequiredArgsConstructor;

import org.awaydays.usermanagementservice.model.Tenant;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
@RequiredArgsConstructor
public class TenantRepository {
    private final JdbcClient jdbc;

    public List<Tenant> list() {
        return jdbc.sql("SELECT id, name FROM tenant ORDER BY name").query(Tenant.class).list();
    }

    public Optional<Tenant> find(UUID id) {
        return jdbc.sql("SELECT id, name FROM tenant WHERE id=?")
                .param(id)
                .query(Tenant.class)
                .optional();
    }

    public void create(Tenant tenant) {
        jdbc.sql("INSERT INTO tenant(id,name) VALUES (?,?)")
                .params(tenant.id(), tenant.name())
                .update();
    }

    public int rename(Tenant tenant) {
        return jdbc.sql("UPDATE tenant SET name=? WHERE id=?")
                .params(tenant.name(), tenant.id())
                .update();
    }

    public int delete(UUID id) {
        return jdbc.sql("DELETE FROM tenant WHERE id=?").param(id).update();
    }
}
