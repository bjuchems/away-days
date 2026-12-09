package org.awaydays.generaldataservice.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import org.awaydays.commons.bootstrap.BootstrapCredentials;
import org.awaydays.commons.bootstrap.BootstrapStatus;
import org.awaydays.generaldataservice.component.AdministratorPasswordFile;
import org.awaydays.generaldataservice.component.ServiceCredentials;
import org.awaydays.generaldataservice.configuration.SetupProperties;
import org.awaydays.generaldataservice.external.UserManagementClient;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Service;

import java.io.IOException;

@Service
@Order(2)
@RequiredArgsConstructor
@Slf4j
public class InitialAdministratorStep implements SetupStep {
    private final AdministratorPasswordFile administratorPasswordFile;
    private final ServiceCredentials serviceCredentials;
    private final SetupProperties setupProperties;
    private final UserManagementClient userManagementClient;

    @Override
    public String name() {
        return "administrator";
    }

    @Override
    public void execute() throws IOException {
        String bearer = serviceCredentials.applicationBearer();
        userManagementClient.ensureSystemTenant(bearer);
        log.info("SYSTEM tenant ready");
        String username = setupProperties.adminUsername();
        BootstrapStatus status = userManagementClient.status(bearer, username);
        if (status == BootstrapStatus.ABSENT || status == BootstrapStatus.PENDING) {
            String password = administratorPasswordFile.prepare(status == BootstrapStatus.PENDING);
            status = userManagementClient.provision(bearer, new BootstrapCredentials(username, password));
        }
        switch (status) {
            case CONFLICT ->
                    log.warn(
                            "Initial administrator conflict: an existing account has a different"
                                + " identity, tenant or role. Review it manually.");
            case READY -> {
                if (administratorPasswordFile.publishIfPending()) {
                    log.info(
                            "Initial administrator ready. Credential file:"
                                + " secrets/administrator/{}",
                            administratorPasswordFile.filename());
                } else {
                    log.info("Existing initial administrator verified");
                }
            }
            default ->
                    throw new IllegalStateException("Unexpected administrator provisioning result");
        }
    }
}
