package org.awaydays.commons.bootstrap;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;

public record BootstrapCredentials(
        @NotBlank @Size(max = 255) String username, @NotEmpty String password) {
    @Override
    public String toString() {
        return "Initial administrator credentials";
    }
}
