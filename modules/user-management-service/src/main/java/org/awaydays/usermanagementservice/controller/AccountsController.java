package org.awaydays.usermanagementservice.controller;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

import lombok.RequiredArgsConstructor;

import org.awaydays.usermanagementservice.model.Account;
import org.awaydays.usermanagementservice.model.Profile;
import org.awaydays.usermanagementservice.service.AccountService;
import org.springframework.http.HttpStatus;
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
    private final AccountService accountService;

    public record Create(@Valid @NotNull Profile profile, @NotEmpty String password) {
        @Override
        public String toString() {
            return "Create account";
        }
    }

    @GetMapping("/me")
    public Account me() {
        return accountService.me();
    }

    @GetMapping("/accounts")
    public List<Account> list() {
        return accountService.list();
    }

    @PostMapping("/accounts")
    @ResponseStatus(HttpStatus.CREATED)
    public Account create(@Valid @RequestBody Create request) {
        return accountService.create(request.profile(), request.password());
    }

    @GetMapping("/accounts/{id}")
    public Account get(@PathVariable UUID id) {
        return accountService.get(id);
    }

    @PutMapping("/accounts/{id}")
    public Account edit(
            @PathVariable UUID id,
            @Valid @RequestBody Profile profile) {
        return accountService.edit(id, profile);
    }

    @DeleteMapping("/accounts/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable UUID id) {
        accountService.delete(id);
    }
}
