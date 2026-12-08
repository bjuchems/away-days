package org.awaydays.generaldataservice.configuration;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.net.URI;
import java.nio.file.Path;

@ConfigurationProperties("setup")
public record SetupProperties(
        URI adminOrigin,
        String adminUsername,
        Path credentialDirectory,
        boolean preventPasswordReuse,
        boolean passwordBlocklistEnabled) {}
