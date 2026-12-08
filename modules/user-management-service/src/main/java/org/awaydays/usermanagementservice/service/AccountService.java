package org.awaydays.usermanagementservice.service;

import feign.FeignException;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import org.awaydays.usermanagementservice.component.IdentityDirectory;
import org.awaydays.usermanagementservice.component.UsernameValidator;
import org.awaydays.usermanagementservice.model.Account;
import org.awaydays.usermanagementservice.model.Profile;
import org.awaydays.usermanagementservice.model.Tenant;
import org.awaydays.usermanagementservice.repository.AccountRepository;
import org.awaydays.usermanagementservice.repository.AccountRepository.Row;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import tools.jackson.databind.ObjectMapper;

import java.util.List;
import java.util.Set;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class AccountService {
    public enum BootstrapStatus {
        ABSENT,
        PENDING,
        READY,
        CONFLICT
    }

    private final AccountRepository accounts;
    private final IdentityDirectory identities;
    private final ObjectMapper json;
    private final TenantService tenants;
    private final UsernameValidator usernames;

    public Account administrator(UUID subject) {
        log.info("Administrator profile requested");
        return accounts.administrator(subject)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.FORBIDDEN))
                .account();
    }

    public List<Account> list() {
        log.info("Users listed");
        return accounts.list().stream().map(Row::account).toList();
    }

    public Account get(UUID id) {
        log.info("User requested {}", id);
        return row(id).account();
    }

    public synchronized BootstrapStatus status(String username) {
        validateUsername(username);
        log.info("Initial administrator checked");
        var existing = accounts.byUsername(username);
        if (existing.isEmpty())
            return identities.find(username).isEmpty()
                    ? BootstrapStatus.ABSENT
                    : BootstrapStatus.CONFLICT;
        Row row = existing.get();
        if (!row.account().profile().isAdministrator()
                || !Tenant.SYSTEM_ID.equals(row.account().profile().tenantId())) {
            return BootstrapStatus.CONFLICT;
        }
        if ("CREATING".equals(row.state())) return BootstrapStatus.PENDING;
        if ("ACTIVE".equals(row.state())
                && identities
                        .find(username)
                        .filter(user -> user.id().equals(row.subject()))
                        .isPresent()) {
            return BootstrapStatus.READY;
        }
        return BootstrapStatus.CONFLICT;
    }

    public synchronized BootstrapStatus bootstrap(String username, String password) {
        tenants.ensureSystem();
        BootstrapStatus status = status(username);
        if (status == BootstrapStatus.ABSENT || status == BootstrapStatus.PENDING) {
            create(
                    new Profile(
                            username,
                            null,
                            null,
                            null,
                            null,
                            null,
                            Set.of(Profile.Role.SYSTEM_ADMINISTRATOR),
                            Tenant.SYSTEM_ID),
                    password,
                    true);
            return BootstrapStatus.READY;
        }
        return status;
    }

    public synchronized Account create(Profile profile, String password) {
        return create(profile, password, false);
    }

    public synchronized Account edit(UUID id, Profile profile) {
        validate(profile);
        Row row = row(id);
        if (!"ACTIVE".equals(row.state())) throw conflict();
        if (!row.account().profile().username().equals(profile.username())) {
            if (accounts.byUsername(profile.username())
                    .filter(user -> !user.account().id().equals(id))
                    .isPresent()) throw conflict();
            accounts.stageRename(id, profile, json.writeValueAsString(profile));
            completeRename(row, profile);
        } else {
            accounts.edit(id, profile);
        }
        log.info("User edited {}", id);
        return new Account(id, profile);
    }

    public synchronized void delete(UUID id) {
        Row row = row(id);
        if (row.subject() == null || "RENAMING".equals(row.state())) throw conflict();
        accounts.markDeleting(id);
        identities.delete(row.subject());
        accounts.remove(id);
        log.info("User deleted {}", id);
    }

    @Scheduled(fixedDelay = 30000)
    public synchronized void resumeChanges() {
        for (Row row : accounts.unfinishedChanges()) {
            try {
                if ("DELETING".equals(row.state())) {
                    delete(row.account().id());
                } else {
                    completeRename(row, json.readValue(row.pendingProfile(), Profile.class));
                    log.info("User edit recovered {}", row.account().id());
                }
            } catch (RuntimeException error) {
                log.warn("Could not complete pending user change for {}", row.account().id());
            }
        }
    }

    private Account create(Profile profile, String password, boolean temporaryPassword) {
        validate(profile);
        if (password == null || password.isBlank() || password.length() > 1024) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid password");
        }
        Row existing = accounts.byUsername(profile.username()).orElse(null);
        UUID id;
        if (existing == null) {
            id = UUID.randomUUID();
            accounts.reserve(id, profile);
        } else {
            if (!"CREATING".equals(existing.state())
                    || !profile.equals(existing.account().profile())) throw conflict();
            id = existing.account().id();
        }
        UUID subject;
        try {
            subject = identities.provision(id, profile.username(), password, temporaryPassword);
        } catch (ResponseStatusException error) {
            if (error.getStatusCode() == HttpStatus.CONFLICT
                    || error.getStatusCode() == HttpStatus.BAD_REQUEST) accounts.remove(id);
            throw error;
        }
        accounts.activate(id, subject);
        log.info("User created {}", id);
        return new Account(id, profile);
    }

    private void completeRename(Row row, Profile desired) {
        UUID id = row.account().id();
        try {
            identities.rename(row.subject(), desired.username());
        } catch (FeignException.BadRequest | FeignException.Conflict rejected) {
            accounts.cancelRename(id, row.account().profile().username());
            throw rejected;
        }
        accounts.edit(id, desired);
    }

    private void validate(Profile profile) {
        validateUsername(profile.username());
        if (!profile.isTenantMembershipValid())
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        tenants.get(profile.tenantId());
    }

    private void validateUsername(String username) {
        if (!usernames.accepts(username))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid username");
    }

    private Row row(UUID id) {
        return accounts.byId(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }

    private ResponseStatusException conflict() {
        return new ResponseStatusException(HttpStatus.CONFLICT);
    }
}
