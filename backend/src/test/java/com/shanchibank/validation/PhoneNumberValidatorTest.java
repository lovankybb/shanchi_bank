package com.shanchibank.validation;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.constraints.NotBlank;
import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class PhoneNumberValidatorTest {

    private final Validator validator = Validation.buildDefaultValidatorFactory().getValidator();

    private record SamplePayload(
            @NotBlank(message = "Số điện thoại không được để trống")
            @ValidPhoneNumber
            String phoneNumber
    ) {
    }

    @Test
    void acceptsValidLocalAndInternationalFormats() {
        assertThat(validator.validate(new SamplePayload("0987654312"))).isEmpty();
        assertThat(validator.validate(new SamplePayload("+84 987 654 312"))).isEmpty();
        assertThat(validator.validate(new SamplePayload("035-123-4567"))).isEmpty();
        assertThat(PhoneNumberValidator.normalize("+84 987 654 312")).isEqualTo("0987654312");
    }

    @Test
    void rejectsInvalidPhoneFormatsWithCustomMessage() {
        Set<ConstraintViolation<SamplePayload>> badPrefix = validator.validate(new SamplePayload("0123456789"));
        assertThat(badPrefix).hasSize(1);
        assertThat(badPrefix.iterator().next().getMessage()).contains("không hợp lệ");

        assertThat(validator.validate(new SamplePayload("abc"))).hasSize(1);
    }

    @Test
    void delegatesBlankValidationToNotBlankWithoutDuplicateViolation() {
        Set<ConstraintViolation<SamplePayload>> blank = validator.validate(new SamplePayload(" "));
        assertThat(blank).hasSize(1);
        assertThat(blank.iterator().next().getMessage()).isEqualTo("Số điện thoại không được để trống");
    }
}
