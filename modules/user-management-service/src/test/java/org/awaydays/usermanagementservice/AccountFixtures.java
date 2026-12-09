package org.awaydays.usermanagementservice;

import lombok.RequiredArgsConstructor;

import org.awaydays.usermanagementservice.model.Account;
import org.awaydays.usermanagementservice.model.Profile;
import org.awaydays.usermanagementservice.repository.AccountRepository;
import org.springframework.boot.test.context.TestComponent;

import java.util.UUID;

@TestComponent
@RequiredArgsConstructor
class AccountFixtures {
    private final AccountRepository accountRepository;

    Account activate(Profile profile, UUID subject) {
        var id = UUID.randomUUID();
        accountRepository.reserve(id, profile);
        accountRepository.activate(id, subject);
        return new Account(id, profile);
    }
}
