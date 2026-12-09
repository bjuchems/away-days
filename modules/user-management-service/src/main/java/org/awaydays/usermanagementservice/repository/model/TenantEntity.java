package org.awaydays.usermanagementservice.repository.model;

import jakarta.persistence.Entity;
import jakarta.persistence.Table;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import org.awaydays.usermanagementservice.model.Tenant;

@Entity
@Table(name = "tenant")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class TenantEntity extends AssignedIdEntity {
    private String name;

    public TenantEntity(Tenant tenant) {
        super(tenant.id());
        this.name = tenant.name();
    }
}
