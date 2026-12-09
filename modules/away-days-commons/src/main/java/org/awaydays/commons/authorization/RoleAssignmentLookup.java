package org.awaydays.commons.authorization;

import java.util.Optional;
import java.util.UUID;

@FunctionalInterface
public interface RoleAssignmentLookup {
    Optional<RoleAssignment> findBySubject(UUID subject);
}
