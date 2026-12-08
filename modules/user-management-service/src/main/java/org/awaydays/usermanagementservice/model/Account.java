package org.awaydays.usermanagementservice.model;

import com.fasterxml.jackson.annotation.JsonUnwrapped;

import java.util.UUID;

public record Account(UUID id, @JsonUnwrapped Profile profile) {}
