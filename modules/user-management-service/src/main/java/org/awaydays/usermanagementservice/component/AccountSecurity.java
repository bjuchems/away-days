package org.awaydays.usermanagementservice.component;

import lombok.RequiredArgsConstructor;

import org.awaydays.commons.authorization.ManagementSecurity;
import org.awaydays.commons.authorization.Privilege;
import org.awaydays.usermanagementservice.model.Account;
import org.awaydays.usermanagementservice.model.Profile;
import org.awaydays.usermanagementservice.model.Tenant;
import org.awaydays.usermanagementservice.repository.AccountRepository;
import org.awaydays.usermanagementservice.repository.model.AccountEntity;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

import java.util.UUID;

@Component
@RequiredArgsConstructor
public class AccountSecurity {
    private final AccountRepository accountRepository;
    private final ManagementSecurity managementSecurity;

    public boolean canManageProfile(Profile profile) {
        return profile != null
                && managementSecurity.hasPrivilege(requiredPrivilege(profile), profile.tenantId());
    }

    public Account currentManager() {
        return managementSecurity.currentSubject()
                .flatMap(accountRepository::activeBySubject)
                .map(AccountEntity::account)
                .filter(account -> account.profile().hasPrivilege(Privilege.MANAGE_TENANT_ACCOUNTS))
                .orElseThrow(() -> new AccessDeniedException("Management access required"));
    }

    public AccountEntity managedAccount(UUID id, Profile proposed) {
        Profile actor = currentManager().profile();
        AccountEntity accountEntity = accountRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        if (!canManage(actor, accountEntity.getProfile())
                || (proposed != null && !canManage(actor, proposed))) {
            throw new AccessDeniedException("Account outside management scope");
        }
        return accountEntity;
    }

    private boolean canManage(Profile actor, Profile target) {
        return actor.hasPrivilege(requiredPrivilege(target), target.tenantId());
    }

    private Privilege requiredPrivilege(Profile target) {
        return target.isAdministrator() || Tenant.SYSTEM_ID.equals(target.tenantId())
                ? Privilege.MANAGE_NON_TENANT_ACCOUNTS
                : Privilege.MANAGE_TENANT_ACCOUNTS;
    }
}
