package com.shanchibank.validation;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Validates an exact-length numeric string (e.g., 6-digit OTP/PIN or 10-digit account number),
 * delegating empty/blank checks to {@code @NotBlank} when the field is required.
 */
@Documented
@Constraint(validatedBy = DigitsCodeValidator.class)
@Target({ElementType.FIELD, ElementType.PARAMETER, ElementType.RECORD_COMPONENT})
@Retention(RetentionPolicy.RUNTIME)
public @interface ValidDigitsCode {

    int length() default 6;

    String message() default "{validation.otp.format}";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};
}
