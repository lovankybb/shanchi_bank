package com.shanchibank.exception;

import com.shanchibank.i18n.MessageResolver;
import com.shanchibank.validation.ValidDigitsCode;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.ConstraintViolationException;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.Test;
import org.springframework.context.support.ResourceBundleMessageSource;
import org.springframework.http.HttpInputMessage;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.validation.beanvalidation.LocalValidatorFactoryBean;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class GlobalExceptionHandlerTest {

    private record SampleConstraintTarget(
            @ValidDigitsCode(message = "{validation.otp.format}")
            String otp
    ) {
    }

    @RestController
    static class MethodValidationStubController {
        @GetMapping("/stub/validate")
        public String validateParam(@RequestParam("otp") @ValidDigitsCode(message = "{validation.otp.format}") String otp) {
            return otp;
        }
    }

    @Test
    void handlesUnreadableJsonAccessDeniedAndUnexpectedErrorsInConfiguredLocale() {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/v1/auth/login");

        GlobalExceptionHandler viHandler = new GlobalExceptionHandler(MessageResolver.defaultResolver());
        ResponseEntity<Map<String, Object>> badJsonVi = viHandler.handleUnreadableBody(
                new HttpMessageNotReadableException("bad json", mock(HttpInputMessage.class)), request);
        assertThat(badJsonVi.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(badJsonVi.getBody()).containsEntry("errorCode", "INVALID_JSON");
        assertThat((String) badJsonVi.getBody().get("message")).doesNotContain("json", "JSON");

        ResponseEntity<Map<String, Object>> deniedVi = viHandler.handleAccessDenied(
                new AccessDeniedException("denied"), request);
        assertThat(deniedVi.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(deniedVi.getBody()).containsEntry("errorCode", "FORBIDDEN");

        ResponseEntity<Map<String, Object>> internalVi = viHandler.handleUnexpected(
                new RuntimeException("secret internal database error"), request);
        assertThat(internalVi.getStatusCode()).isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR);
        assertThat(internalVi.getBody()).containsEntry("errorCode", "INTERNAL_ERROR");
        assertThat((String) internalVi.getBody().get("message")).doesNotContain("secret internal database error");

        GlobalExceptionHandler enHandler = new GlobalExceptionHandler(MessageResolver.forLocale(Locale.ENGLISH));
        ResponseEntity<Map<String, Object>> badJsonEn = enHandler.handleUnreadableBody(
                new HttpMessageNotReadableException("bad json", mock(HttpInputMessage.class)), request);
        assertThat(badJsonEn.getBody()).containsEntry("message", "The request format is invalid. Please try again.");
    }

    @Test
    void handlesApiExceptionWithDetailsAndConstraintViolationExceptions() {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/v1/auth/login/verify");
        GlobalExceptionHandler enHandler = new GlobalExceptionHandler(MessageResolver.forLocale(Locale.ENGLISH));

        ApiException withDetails = ApiException.ofWithDetails(
                ErrorCode.INVALID_OTP,
                "error.otp.invalid_remaining",
                Map.of("attemptsRemaining", 2),
                2
        );
        ResponseEntity<Map<String, Object>> apiRes = enHandler.handleApiException(withDetails, request);
        assertThat(apiRes.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(apiRes.getBody()).containsEntry("errorCode", "INVALID_OTP");
        assertThat(apiRes.getBody()).containsEntry("message", "The OTP verification code is incorrect. You have 2 attempts remaining.");
        assertThat(apiRes.getBody()).containsEntry("details", Map.of("attemptsRemaining", 2));

        Validator validator = Validation.buildDefaultValidatorFactory().getValidator();
        Set<ConstraintViolation<SampleConstraintTarget>> violations = validator.validate(new SampleConstraintTarget("12"));
        ResponseEntity<Map<String, Object>> cvRes =
                enHandler.handleConstraintViolation(new ConstraintViolationException(violations), request);
        assertThat(cvRes.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(cvRes.getBody()).containsEntry("errorCode", "VALIDATION_ERROR");
        @SuppressWarnings("unchecked")
        Map<String, String> fieldErrors = (Map<String, String>) cvRes.getBody().get("fieldErrors");
        assertThat(fieldErrors).containsKey("otp");
    }

    @Test
    void handlesMethodValidationExceptionForRequestParameters() throws Exception {
        ResourceBundleMessageSource messageSource = new ResourceBundleMessageSource();
        messageSource.setBasenames("ValidationMessages", "messages");
        messageSource.setDefaultEncoding(StandardCharsets.UTF_8.name());
        messageSource.setFallbackToSystemLocale(false);

        LocalValidatorFactoryBean validator = new LocalValidatorFactoryBean();
        validator.setValidationMessageSource(messageSource);
        validator.afterPropertiesSet();

        MockMvc mockMvc = MockMvcBuilders.standaloneSetup(new MethodValidationStubController())
                .setControllerAdvice(new GlobalExceptionHandler(MessageResolver.defaultResolver()))
                .setValidator(validator)
                .build();

        mockMvc.perform(get("/stub/validate").param("otp", "12"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.fieldErrors.otp").exists());
    }
}
