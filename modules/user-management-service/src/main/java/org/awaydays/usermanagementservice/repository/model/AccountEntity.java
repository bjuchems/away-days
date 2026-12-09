package org.awaydays.usermanagementservice.repository.model;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Table;

import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import org.awaydays.commons.authorization.Role;
import org.awaydays.usermanagementservice.model.Account;
import org.awaydays.usermanagementservice.model.AccountState;
import org.awaydays.usermanagementservice.model.Profile;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

@Entity
@Table(name = "account")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class AccountEntity extends AssignedIdEntity {
    @Getter private UUID subject;

    private String username;
    private String firstName;
    private String lastName;
    private String jobTitle;
    @Column(length = 4000)
    private String notes;
    private String email;
    private UUID tenantId;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "account_roles", joinColumns = @JoinColumn(name = "account_id"))
    @Enumerated(EnumType.STRING)
    @Column(name = "role", nullable = false)
    private Set<Role> roles = new HashSet<>();

    private String loginKey;
    @Enumerated(EnumType.STRING)
    @Column(length = 10, nullable = false)
    @Getter
    private AccountState state;
    @Column(columnDefinition = "text")
    @Getter
    private String pendingProfile;
    private UUID pendingTenant;

    public AccountEntity(UUID id, Profile profile) {
        super(id);
        applyProfile(profile);
        this.state = AccountState.CREATING;
    }

    public Profile getProfile() {
        return new Profile(username, firstName, lastName, jobTitle, notes, email, roles, tenantId);
    }

    public Account account() {
        return new Account(getId(), getProfile());
    }

    public void completeEdit(Profile profile) {
        applyProfile(profile);
        state = AccountState.ACTIVE;
        pendingProfile = null;
        pendingTenant = null;
    }

    private void applyProfile(Profile profile) {
        username = profile.username();
        loginKey = profile.loginKey();
        firstName = profile.firstName();
        lastName = profile.lastName();
        jobTitle = profile.jobTitle();
        notes = profile.notes();
        email = profile.email();
        tenantId = profile.tenantId();
        roles.clear();
        roles.addAll(profile.roles());
    }
}
