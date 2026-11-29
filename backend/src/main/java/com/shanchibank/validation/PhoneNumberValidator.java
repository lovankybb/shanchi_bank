package com.shanchibank.validation;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;

import java.util.regex.Pattern;

public class PhoneNumberValidator implements ConstraintValidator<ValidPhoneNumber, String> {

    public static final Pattern VN_MOBILE_PATTERN = Pattern.compile("^(?:\\+84|0)(3|5|7|8|9)[0-9]{8}$");

    @Override
    public boolean isValid(String value, ConstraintValidatorContext context) {
        if (value == null || value.isBlank()) {
            // Leave empty/null handling to @NotBlank
            return true;
        }
        String normalized = normalize(value);
        return VN_MOBILE_PATTERN.matcher(normalized).matches();
    }

    public static String normalize(String rawPhone) {
        if (rawPhone == null) {
            return null;
        }
        String cleaned = rawPhone.replaceAll("[\\s.-]", "").trim();
        if (cleaned.startsWith("+84") && VN_MOBILE_PATTERN.matcher(cleaned).matches()) {
            return "0" + cleaned.substring(3);
        }
        return cleaned;
    }
}
