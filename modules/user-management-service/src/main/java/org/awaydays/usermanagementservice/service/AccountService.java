package org.awaydays.usermanagementservice.service;

import feign.FeignException;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import org.awaydays.commons.authorization.Privilege;
import org.awaydays.commons.authorization.Role;
import org.awaydays.commons.bootstrap.BootstrapStatus;
import org.awaydays.usermanagementservice.component.AccountSecurity;
import org.awaydays.usermanagementservice.component.IdentityDirectory;
import org.awaydays.usermanagementservice.component.UsernameValidator;
import org.awaydays.usermanagementservice.model.Account;
import org.awaydays.usermanagementservice.model.AccountState;
import org.awaydays.usermanagementservice.model.Profile;
import org.awaydays.usermanagementservice.model.Tenant;
import org.awaydays.usermanagementservice.repository.AccountRepository;
import org.awaydays.usermanagementservice.repository.model.AccountEntity;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.security.access.prepost.PreAuthorize;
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
    private final AccountRepository accountRepository;
    private final AccountSecurity accountSecurity;
    private final IdentityDirectory identityDirectory;
    private final ObjectMapper objectMapper;
    private final TenantService tenantService;
    private final UsernameValidator usernameValidator;

    @PreAuthorize("@managementSecurity.hasPrivilege('MANAGE_TENANT_ACCOUNTS')")
    public Account me() {
        return accountSecurity.currentManager();
    }

    @PreAuthorize("@managementSecurity.hasPrivilege('MANAGE_TENANT_ACCOUNTS')")
    public List<Account> list() {
        log.info("Users listed");
        Account actor = accountSecurity.currentManager();
        var accountEntities = actor.privileges().contains(Privilege.MANAGE_NON_TENANT_ACCOUNTS)
                ? accountRepository.findAllByOrderByLoginKeyAsc()
                : accountRepository.tenantAccounts(actor.profile().tenantId(), Role.SYSTEM_ADMINISTRATOR);
        return accountEntities.stream().map(AccountEntity::account).toList();
    }

    @PreAuthorize("@managementSecurity.hasPrivilege('MANAGE_TENANT_ACCOUNTS')")
    public Account get(UUID id) {
        log.info("User requested {}", id);
        return accountSecurity.managedAccount(id, null).account();
    }

    @PreAuthorize("@managementSecurity.isBootstrapClient()")
    public synchronized BootstrapStatus status(String username) {
        validateUsername(username);
        log.info("Initial administrator checked");
        var existing = accountRepository.byUsername(username);
        if (existing.isEmpty())
            return identityDirectory.find(username).isEmpty()
                    ? BootstrapStatus.ABSENT
                    : BootstrapStatus.CONFLICT;
        AccountEntity accountEntity = existing.get();
        if (!accountEntity.getProfile().isAdministrator()
                || !Tenant.SYSTEM_ID.equals(accountEntity.getProfile().tenantId())) {
            return BootstrapStatus.CONFLICT;
        }
        if (accountEntity.getState() == AccountState.CREATING) return BootstrapStatus.PENDING;
        if (accountEntity.getState() == AccountState.ACTIVE
                && identityDirectory
                        .find(username)
                        .filter(user -> user.id().equals(accountEntity.getSubject()))
                        .isPresent()) {
            return BootstrapStatus.READY;
        }
        return BootstrapStatus.CONFLICT;
    }

    @PreAuthorize("@managementSecurity.isBootstrapClient()")
    public synchronized BootstrapStatus bootstrap(String username, String password) {
        tenantService.ensureSystem();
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
                            Set.of(Role.SYSTEM_ADMINISTRATOR),
                            Tenant.SYSTEM_ID),
                    password,
                    true);
            return BootstrapStatus.READY;
        }
        return status;
    }

    @PreAuthorize("@accountSecurity.canManageProfile(#profile)")
    public synchronized Account create(Profile profile, String password) {
        return create(profile, password, false);
    }

    @PreAuthorize("@accountSecurity.canManageProfile(#profile)")
    public synchronized Account edit(UUID id, Profile profile) {
        AccountEntity accountEntity = accountSecurity.managedAccount(id, profile);
        validate(profile);
        if (accountEntity.getState() != AccountState.ACTIVE) throw conflict();
        if (!accountEntity.getProfile().username().equals(profile.username())) {
            if (accountRepository.byUsername(profile.username())
                    .filter(user -> !user.getId().equals(id))
                    .isPresent()) throw conflict();
            accountRepository.stageRename(
                    id, profile.loginKey(), objectMapper.writeValueAsString(profile), profile.tenantId());
            completeRename(accountEntity, profile);
        } else {
            accountRepository.edit(id, profile);
        }
        log.info("User edited {}", id);
        return new Account(id, profile);
    }

    @PreAuthorize("@managementSecurity.hasPrivilege('MANAGE_TENANT_ACCOUNTS')")
    public synchronized void delete(UUID id) {
        AccountEntity accountEntity = accountSecurity.managedAccount(id, null);
        if (accountEntity.getSubject() == null || accountEntity.getState() == AccountState.RENAMING) throw conflict();
        accountRepository.markDeleting(id);
        completeDeletion(accountEntity);
    }

    @Scheduled(fixedDelay = 30000)
    public synchronized void resumeChanges() {
        for (AccountEntity accountEntity : accountRepository.unfinishedChanges()) {
            try {
                if (accountEntity.getState() == AccountState.DELETING) {
                    completeDeletion(accountEntity);
                } else {
                    completeRename(accountEntity, objectMapper.readValue(accountEntity.getPendingProfile(), Profile.class));
                    log.info("User edit recovered {}", accountEntity.getId());
                }
            } catch (RuntimeException error) {
                log.warn("Could not complete pending user change for {}", accountEntity.getId());
            }
        }
    }

    private Account create(Profile profile, String password, boolean temporaryPassword) {
        validate(profile);
        if (password == null || password.isBlank() || password.length() > 1024) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid password");
        }
        AccountEntity existing = accountRepository.byUsername(profile.username()).orElse(null);
        UUID id;
        if (existing == null) {
            id = UUID.randomUUID();
            accountRepository.reserve(id, profile);
        } else {
            if (existing.getState() != AccountState.CREATING
                    || !profile.equals(existing.getProfile())) throw conflict();
            id = existing.getId();
        }
        UUID subject;
        try {
            subject = identityDirectory.provision(id, profile.username(), password, temporaryPassword);
        } catch (ResponseStatusException error) {
            if (error.getStatusCode() == HttpStatus.CONFLICT
                    || error.getStatusCode() == HttpStatus.BAD_REQUEST) accountRepository.remove(id);
            throw error;
        }
        accountRepository.activate(id, subject);
        log.info("User created {}", id);
        return new Account(id, profile);
    }

    private void completeDeletion(AccountEntity accountEntity) {
        identityDirectory.delete(accountEntity.getSubject());
        accountRepository.remove(accountEntity.getId());
        log.info("User deleted {}", accountEntity.getId());
    }

    private void completeRename(AccountEntity accountEntity, Profile desired) {
        UUID id = accountEntity.getId();
        try {
            identityDirectory.rename(accountEntity.getSubject(), desired.username());
        } catch (FeignException.BadRequest | FeignException.Conflict rejected) {
            accountRepository.cancelRename(id, accountEntity.getProfile().loginKey());
            throw rejected;
        }
        accountRepository.edit(id, desired);
    }

    private void validate(Profile profile) {
        validateUsername(profile.username());
        if (!profile.isTenantMembershipValid())
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        tenantService.requireExisting(profile.tenantId());
    }

    private void validateUsername(String username) {
        if (!usernameValidator.accepts(username))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid username");
    }

    private ResponseStatusException conflict() {
        return new ResponseStatusException(HttpStatus.CONFLICT);
    }
}
