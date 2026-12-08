package org.awaydays.generaldataservice.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import org.awaydays.generaldataservice.component.AdministratorPasswordFile;
import org.awaydays.generaldataservice.component.ServiceCredentials;
import org.awaydays.generaldataservice.configuration.SetupProperties;
import org.awaydays.generaldataservice.external.UserManagementClient;
import org.awaydays.generaldataservice.external.UserManagementClient.Credentials;
import org.awaydays.generaldataservice.external.UserManagementClient.Status;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Service;

import java.io.IOException;

@Service
@Order(2)
@RequiredArgsConstructor
@Slf4j
public class InitialAdministratorStep implements SetupStep {
    private final ServiceCredentials credentials;
    private final UserManagementClient management;
    private final AdministratorPasswordFile passwordFile;
    private final SetupProperties settings;

    @Override
    public String name() {
        return "administrator";
    }

    @Override
    public void execute() throws IOException {
        String bearer = credentials.applicationBearer();
        management.ensureSystemTenant(bearer);
        log.info("SYSTEM tenant ready");
        String username = settings.adminUsername();
        Status status = management.status(bearer, username);
        if (status == Status.ABSENT || status == Status.PENDING) {
            String password = passwordFile.prepare(status == Status.PENDING);
            status = management.provision(bearer, new Credentials(username, password));
        }
        switch (status) {
            case CONFLICT ->
                    log.warn(
                            "Initial administrator conflict: an existing account has a different"
                                + " identity, tenant or role. Review it manually.");
            case READY -> {
                if (passwordFile.publishIfPending()) {
                    log.info(
                            "Initial administrator ready. Credential file:"
                                + " secrets/administrator/{}",
                            passwordFile.filename());
                } else {
                    log.info("Existing initial administrator verified");
                }
            }
            default ->
                    throw new IllegalStateException("Unexpected administrator provisioning result");
        }
    }
}
