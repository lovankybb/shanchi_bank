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

class DigitsCodeValidatorTest {

    private record SampleCodesPayload(
            @NotBlank(message = "{validation.otp.required}")
            @ValidDigitsCode(message = "{validation.otp.format}")
            String otp,

            @ValidDigitsCode(length = 10, message = "{validation.accountNumber.format}")
            String accountNumber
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
    void validatesSixDigitOtpAndTenDigitOptionalAccountNumberWithInterpolatedLength() {
        Validator viValidator = validatorForLocale(Locale.ROOT);
        assertThat(viValidator.validate(new SampleCodesPayload("123456", "8888666699"))).isEmpty();
        assertThat(viValidator.validate(new SampleCodesPayload("123456", null))).isEmpty();
        assertThat(viValidator.validate(new SampleCodesPayload("123456", ""))).isEmpty();

        Set<ConstraintViolation<SampleCodesPayload>> badAccountVi =
                viValidator.validate(new SampleCodesPayload("123456", "12345"));
        assertThat(badAccountVi).hasSize(1);
        assertThat(badAccountVi.iterator().next().getMessage())
                .isEqualTo("Số tài khoản mong muốn phải gồm đúng 10 chữ số.");

        assertThat(viValidator.validate(new SampleCodesPayload("123456", "ABC1234567"))).hasSize(1);
        assertThat(viValidator.validate(new SampleCodesPayload("123456", "١٢٣٤٥٦٧٨٩٠"))).hasSize(1);

        Validator enValidator = validatorForLocale(Locale.ENGLISH);
        Set<ConstraintViolation<SampleCodesPayload>> badAccountEn =
                enValidator.validate(new SampleCodesPayload("123456", "12345"));
        assertThat(badAccountEn).hasSize(1);
        assertThat(badAccountEn.iterator().next().getMessage())
                .isEqualTo("Desired account number must be exactly 10 digits.");
    }

    @Test
    void delegatesEmptyAndBlankOtpToNotBlankWithoutDuplicateViolation() {
        Validator viValidator = validatorForLocale(Locale.ROOT);
        Set<ConstraintViolation<SampleCodesPayload>> blankOtp =
                viValidator.validate(new SampleCodesPayload("  ", null));
        assertThat(blankOtp).hasSize(1);
        assertThat(blankOtp.iterator().next().getMessage()).isEqualTo("Vui lòng nhập mã xác thực OTP.");
    }
}
