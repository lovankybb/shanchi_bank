package com.shanchibank.validation;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;

/**
 * Validates fixed-length ASCII numeric strings. Null or blank inputs are skipped so
 * required fields report {@code @NotBlank} deterministically and optional fields remain optional.
 */
public class DigitsCodeValidator implements ConstraintValidator<ValidDigitsCode, String> {

    private int requiredLength;

    @Override
    public void initialize(ValidDigitsCode constraintAnnotation) {
        if (constraintAnnotation.length() <= 0) {
            throw new IllegalArgumentException("ValidDigitsCode length must be positive");
        }
        this.requiredLength = constraintAnnotation.length();
    }

    @Override
    public boolean isValid(String value, ConstraintValidatorContext context) {
        if (value == null || value.isBlank()) {
            return true;
        }
        if (value.length() != requiredLength) {
            return false;
        }
        for (int i = 0; i < value.length(); i++) {
            char ch = value.charAt(i);
            if (ch < '0' || ch > '9') {
                return false;
            }
        }
        return true;
    }
}
