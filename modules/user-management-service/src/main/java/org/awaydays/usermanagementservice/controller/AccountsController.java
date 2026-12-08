package org.awaydays.usermanagementservice.controller;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

import lombok.RequiredArgsConstructor;

import org.awaydays.usermanagementservice.model.Account;
import org.awaydays.usermanagementservice.model.Profile;
import org.awaydays.usermanagementservice.service.AccountService;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class AccountsController {
    private final AccountService accounts;

    public record Create(@Valid @NotNull Profile profile, @NotEmpty String password) {
        @Override
        public String toString() {
            return "Create account";
        }
    }

    @GetMapping("/me")
    public Account me(Authentication auth) {
        return accounts.administrator(UUID.fromString(auth.getName()));
    }

    @GetMapping("/accounts")
    public List<Account> list() {
        return accounts.list();
    }

    @PostMapping("/accounts")
    @ResponseStatus(HttpStatus.CREATED)
    public Account create(@Valid @RequestBody Create request) {
        return accounts.create(request.profile(), request.password());
    }

    @GetMapping("/accounts/{id}")
    public Account get(@PathVariable UUID id) {
        return accounts.get(id);
    }

    @PutMapping("/accounts/{id}")
    public Account edit(@PathVariable UUID id, @Valid @RequestBody Profile profile) {
        return accounts.edit(id, profile);
    }

    @DeleteMapping("/accounts/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable UUID id) {
        accounts.delete(id);
    }
}
