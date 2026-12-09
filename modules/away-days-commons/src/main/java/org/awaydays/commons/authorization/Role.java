package org.awaydays.commons.authorization;

import java.util.EnumSet;
import java.util.Set;

public enum Role {
    SYSTEM_ADMINISTRATOR(EnumSet.allOf(Privilege.class)),
    TENANT_ADMINISTRATOR(Set.of(
            Privilege.ASSIGN_HOLIDAY_TEMPLATE,
            Privilege.MANAGE_TENANT_ACCOUNTS,
            Privilege.MODIFY_TENANT_SETTINGS,
            Privilege.VIEW_ALL_LEAVE_REQUESTS,
            Privilege.VIEW_ACCEPTED_LEAVE_AND_SUMMARIES)),
    TENANT_LEAVE_MANAGER(Set.of(
            Privilege.DECIDE_OTHER_LEAVE_REQUESTS,
            Privilege.VIEW_ALL_LEAVE_REQUESTS,
            Privilege.VIEW_ACCEPTED_LEAVE_AND_SUMMARIES)),
    TENANT_LEAVE_APPLICANT(Set.of(
            Privilege.CREATE_VIEW_OWN_LEAVE_REQUESTS,
            Privilege.VIEW_ACCEPTED_LEAVE_AND_SUMMARIES)),
    TENANT_LEAVE_SELF_MANAGER(Set.of(Privilege.DECIDE_OWN_LEAVE_REQUESTS));

    private final Set<Privilege> privileges;

    Role(Set<Privilege> privileges) {
        this.privileges = Set.copyOf(privileges);
    }

    public static Set<Privilege> privilegesOf(Set<Role> roles) {
        var granted = EnumSet.noneOf(Privilege.class);
        roles.forEach(role -> granted.addAll(role.privileges));
        return Set.copyOf(granted);
    }
}
