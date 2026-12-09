package org.awaydays.usermanagementservice;

import org.awaydays.commons.authorization.Role;
import org.awaydays.usermanagementservice.model.Profile;

import java.util.Set;
import java.util.UUID;

final class ProfileMother {
    private ProfileMother() {}

    static Profile completeExample(String username, UUID tenantId, Role... roles) {
        return new Profile(username, null, null, null, null, null, Set.of(roles), tenantId);
    }
}
