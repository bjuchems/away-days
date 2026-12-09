package org.awaydays.commons.authorization;

import lombok.RequiredArgsConstructor;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

import java.util.Optional;
import java.util.UUID;

@RequiredArgsConstructor
public class ManagementSecurity {
    public static final String ADMIN_UI = "admin-ui";
    public static final String GENERAL_DATA = "general-data";

    private final String userClientId;
    private final RoleAssignmentLookup roleAssignmentLookup;

    public static boolean isClient(Authentication authentication, String clientId) {
        return authentication instanceof JwtAuthenticationToken token
                && token.isAuthenticated()
                && token.getToken().getExpiresAt() != null
                && clientId.equals(token.getToken().getClaimAsString("azp"));
    }

    public boolean isBootstrapClient() {
        return isClient(SecurityContextHolder.getContext().getAuthentication(), GENERAL_DATA);
    }

    public boolean hasPrivilege(Privilege privilege) {
        return currentRoleAssignment()
                .filter(assignment -> assignment.hasPrivilege(privilege))
                .isPresent();
    }

    public boolean hasPrivilege(Privilege privilege, UUID tenantId) {
        return currentRoleAssignment()
                .filter(assignment -> assignment.hasPrivilege(privilege, tenantId))
                .isPresent();
    }

    public Optional<UUID> currentSubject() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (!isClient(authentication, userClientId) || authentication.getName() == null) {
            return Optional.empty();
        }
        try {
            return Optional.of(UUID.fromString(authentication.getName()));
        } catch (IllegalArgumentException invalidSubject) {
            return Optional.empty();
        }
    }

    private Optional<RoleAssignment> currentRoleAssignment() {
        return currentSubject().flatMap(roleAssignmentLookup::findBySubject);
    }
}
