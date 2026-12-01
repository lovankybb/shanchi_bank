package com.shanchibank.validation;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import jakarta.validation.constraints.NotBlank;
import org.hibernate.validator.HibernateValidator;
import org.junit.jupiter.api.Test;

import java.util.Locale;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class PhoneNumberValidatorTest {

    private record SamplePayload(
            @NotBlank(message = "{validation.phoneNumber.required}")
            @ValidPhoneNumber
            String phoneNumber
    ) {
    }

    private Validator validatorForLocale(Locale locale) {
        ValidatorFactory factory = Validation.byProvider(HibernateValidator.class)
                .configure()
                .defaultLocale(locale)
                .buildValidatorFactory();
        return factory.getValidator();
    }

    @Test
    void acceptsValidLocalAndInternationalFormats() {
        Validator validator = validatorForLocale(Locale.ROOT);
        assertThat(validator.validate(new SamplePayload("0987654312"))).isEmpty();
        assertThat(validator.validate(new SamplePayload("+84 987 654 312"))).isEmpty();
        assertThat(validator.validate(new SamplePayload("035-123-4567"))).isEmpty();
        assertThat(PhoneNumberValidator.normalize("+84 987 654 312")).isEqualTo("0987654312");
    }

    @Test
    void rejectsInvalidPhoneFormatsWithLocalizedMessage() {
        Validator viValidator = validatorForLocale(Locale.ROOT);
        Set<ConstraintViolation<SamplePayload>> badPrefixVi = viValidator.validate(new SamplePayload("0123456789"));
        assertThat(badPrefixVi).hasSize(1);
        assertThat(badPrefixVi.iterator().next().getMessage())
                .contains("chưa đúng định dạng")
                .doesNotContain("{", "}");
        assertThat(viValidator.validate(new SamplePayload("abc"))).hasSize(1);

        Validator enValidator = validatorForLocale(Locale.ENGLISH);
        Set<ConstraintViolation<SamplePayload>> badPrefixEn = enValidator.validate(new SamplePayload("0123456789"));
        assertThat(badPrefixEn).hasSize(1);
        assertThat(badPrefixEn.iterator().next().getMessage())
                .contains("valid Vietnam mobile number")
                .doesNotContain("{", "}");
    }

    @Test
    void delegatesBlankValidationToNotBlankWithoutDuplicateViolation() {
        Validator viValidator = validatorForLocale(Locale.ROOT);
        Set<ConstraintViolation<SamplePayload>> blankVi = viValidator.validate(new SamplePayload(" "));
        assertThat(blankVi).hasSize(1);
        assertThat(blankVi.iterator().next().getMessage()).isEqualTo("Vui lòng nhập số điện thoại.");

        Validator enValidator = validatorForLocale(Locale.ENGLISH);
        Set<ConstraintViolation<SamplePayload>> blankEn = enValidator.validate(new SamplePayload(""));
        assertThat(blankEn).hasSize(1);
        assertThat(blankEn.iterator().next().getMessage()).isEqualTo("Please enter your phone number.");
    }
}
