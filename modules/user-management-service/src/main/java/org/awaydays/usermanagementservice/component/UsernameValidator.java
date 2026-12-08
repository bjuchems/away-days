package org.awaydays.usermanagementservice.component;

import jakarta.validation.Validator;
import jakarta.validation.constraints.Email;

import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Component;

import java.util.regex.Pattern;

@Component
@RequiredArgsConstructor
public class UsernameValidator {
    private static final Pattern PLAIN = Pattern.compile("[\\p{L}\\p{N}._-]+");
    private final Validator validator;

    private record EmailValue(@Email String value) {}

    public boolean accepts(String value) {
        if (value == null || value.isBlank() || value.length() > 255) return false;
        return validator.validate(new EmailValue(value)).isEmpty()
                || PLAIN.matcher(value).matches();
    }
}
