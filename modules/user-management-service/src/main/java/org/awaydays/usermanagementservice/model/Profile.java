package org.awaydays.usermanagementservice.model;

import com.fasterxml.jackson.annotation.JsonIgnore;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import org.awaydays.commons.authorization.Role;
import org.awaydays.commons.authorization.RoleAssignment;

import java.util.Collections;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

public record Profile(
        @NotBlank @Size(max = 255) String username,
        @Size(max = 255) String firstName,
        @Size(max = 255) String lastName,
        @Size(max = 255) String jobTitle,
        @Size(max = 4000) String notes,
        @Email @Size(max = 255) String email,
        @NotNull Set<@NotNull Role> roles,
        @NotNull UUID tenantId) implements RoleAssignment {

    public Profile {
        if (roles != null) roles = Collections.unmodifiableSet(new HashSet<>(roles));
    }

    public static String loginKey(String username) {
        return username.toLowerCase(Locale.ROOT);
    }

    public String loginKey() {
        return loginKey(username);
    }

    @JsonIgnore
    @AssertTrue
    public boolean isTenantMembershipValid() {
        return !Tenant.SYSTEM_ID.equals(tenantId) || isAdministrator();
    }

    @JsonIgnore
    public boolean isAdministrator() {
        return roles != null && roles.contains(Role.SYSTEM_ADMINISTRATOR);
    }
}
