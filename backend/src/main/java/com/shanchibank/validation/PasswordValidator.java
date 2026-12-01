package com.shanchibank.validation;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;

import java.util.regex.Pattern;

/**
 * Enforces Shanchi Bank password complexity (8–128 chars with upper, lower, digit, and special char).
 * Null or blank inputs pass so {@code @NotBlank} produces a deterministic required-field error.
 */
public class PasswordValidator implements ConstraintValidator<ValidPassword, String> {

    public static final Pattern STRONG_PASSWORD_PATTERN = Pattern.compile(
            "^(?=.*\\d)(?=.*[a-z])(?=.*[A-Z])(?=.*[\\W_]).{8,128}$"
    );

    @Override
    public boolean isValid(String value, ConstraintValidatorContext context) {
        if (value == null || value.isBlank()) {
            return true;
        }
        return STRONG_PASSWORD_PATTERN.matcher(value).matches();
    }
}
