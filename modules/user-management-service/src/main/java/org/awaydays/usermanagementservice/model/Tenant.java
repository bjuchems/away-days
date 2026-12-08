package org.awaydays.usermanagementservice.model;

import java.util.UUID;

public record Tenant(UUID id, String name) {
    public static final UUID SYSTEM_ID = UUID.fromString("00000000-0000-4000-8000-000000000001");
}
