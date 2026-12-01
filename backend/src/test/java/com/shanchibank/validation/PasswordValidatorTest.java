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

class PasswordValidatorTest {

    private record SamplePasswordPayload(
            @NotBlank(message = "{validation.password.required}")
            @ValidPassword
            String password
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
    void acceptsStrongPasswordAndRejectsWeakPasswordInBothLocales() {
        Validator viValidator = validatorForLocale(Locale.ROOT);
        assertThat(viValidator.validate(new SamplePasswordPayload("StrongPass!1"))).isEmpty();

        Set<ConstraintViolation<SamplePasswordPayload>> weakVi = viValidator.validate(new SamplePasswordPayload("weak"));
        assertThat(weakVi).hasSize(1);
        assertThat(weakVi.iterator().next().getMessage())
                .contains("8 đến 128 ký tự")
                .doesNotContain("{", "}");

        Validator enValidator = validatorForLocale(Locale.ENGLISH);
        Set<ConstraintViolation<SamplePasswordPayload>> weakEn = enValidator.validate(new SamplePasswordPayload("weak"));
        assertThat(weakEn).hasSize(1);
        assertThat(weakEn.iterator().next().getMessage())
                .contains("8 to 128 characters")
                .doesNotContain("{", "}");
    }

    @Test
    void delegatesEmptyAndBlankInputToNotBlankWithoutDuplicateViolation() {
        Validator viValidator = validatorForLocale(Locale.ROOT);
        Set<ConstraintViolation<SamplePasswordPayload>> emptyVi = viValidator.validate(new SamplePasswordPayload(""));
        assertThat(emptyVi).hasSize(1);
        assertThat(emptyVi.iterator().next().getMessage()).isEqualTo("Vui lòng nhập mật khẩu.");

        Set<ConstraintViolation<SamplePasswordPayload>> blankVi = viValidator.validate(new SamplePasswordPayload("   "));
        assertThat(blankVi).hasSize(1);
        assertThat(blankVi.iterator().next().getMessage()).isEqualTo("Vui lòng nhập mật khẩu.");
    }
}
