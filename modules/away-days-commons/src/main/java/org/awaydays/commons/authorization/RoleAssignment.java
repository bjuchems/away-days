package org.awaydays.commons.authorization;

import java.util.Set;
import java.util.UUID;

public interface RoleAssignment {
    Set<Role> roles();

    UUID tenantId();

    default boolean hasPrivilege(Privilege privilege) {
        return Role.privilegesOf(roles()).contains(privilege);
    }

    default boolean hasPrivilege(Privilege privilege, UUID targetTenantId) {
        return hasPrivilege(privilege)
                && (roles().contains(Role.SYSTEM_ADMINISTRATOR)
                    || (targetTenantId != null && targetTenantId.equals(tenantId())));
    }
}
