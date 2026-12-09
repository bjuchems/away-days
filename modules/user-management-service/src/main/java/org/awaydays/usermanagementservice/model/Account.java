package org.awaydays.usermanagementservice.model;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonUnwrapped;

import org.awaydays.commons.authorization.Privilege;
import org.awaydays.commons.authorization.Role;

import java.util.Set;
import java.util.UUID;

public record Account(UUID id, @JsonUnwrapped Profile profile) {
    @JsonProperty(value = "privileges", access = JsonProperty.Access.READ_ONLY)
    public Set<Privilege> privileges() {
        return Role.privilegesOf(profile.roles());
    }
}
