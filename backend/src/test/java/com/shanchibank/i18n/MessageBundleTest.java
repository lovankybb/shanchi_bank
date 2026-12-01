package com.shanchibank.i18n;

import com.shanchibank.dto.auth.CancelDeviceTransferRequest;
import com.shanchibank.dto.auth.DeviceSwitchConfirmationRequest;
import com.shanchibank.dto.auth.ForgotPasswordRequest;
import com.shanchibank.dto.auth.GenerateTransferCodeRequest;
import com.shanchibank.dto.auth.LoginRequest;
import com.shanchibank.dto.auth.LogoutRequest;
import com.shanchibank.dto.auth.RefreshTokenRequest;
import com.shanchibank.dto.auth.RegisterRequest;
import com.shanchibank.dto.auth.ResendChallengeRequest;
import com.shanchibank.dto.auth.ResetPasswordRequest;
import com.shanchibank.dto.auth.VerifyDeviceRequest;
import com.shanchibank.dto.auth.VerifyDeviceTransferRequest;
import com.shanchibank.exception.ErrorCode;
import com.shanchibank.validation.ValidDigitsCode;
import com.shanchibank.validation.ValidPassword;
import com.shanchibank.validation.ValidPhoneNumber;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.lang.annotation.Annotation;
import java.lang.reflect.RecordComponent;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Properties;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

class MessageBundleTest {

    private static final List<Class<?>> REQUEST_DTOS = List.of(
            CancelDeviceTransferRequest.class,
            DeviceSwitchConfirmationRequest.class,
            ForgotPasswordRequest.class,
            GenerateTransferCodeRequest.class,
            LoginRequest.class,
            LogoutRequest.class,
            RefreshTokenRequest.class,
            RegisterRequest.class,
            ResendChallengeRequest.class,
            ResetPasswordRequest.class,
            VerifyDeviceRequest.class,
            VerifyDeviceTransferRequest.class
    );

    private static final Set<Class<? extends Annotation>> VALIDATION_ANNOTATIONS = Set.of(
            NotBlank.class,
            Size.class,
            Pattern.class,
            ValidPhoneNumber.class,
            ValidPassword.class,
            ValidDigitsCode.class
    );

    private static final List<String> DISALLOWED_TECHNICAL_TERMS = List.of(
            "keycloak",
            "oidc",
            "jwt",
            "bff",
            "client_credentials",
            "direct access grants",
            "service account",
            "admin api",
            "backend",
            "json",
            "request body",
            "payload",
            "uuid",
            "regex",
            "redis",
            "postgres",
            "stacktrace",
            "exception"
    );

    @Test
    void validationAndApplicationBundlesHaveCompleteKeyParityAndCleanBankingCopy() throws IOException {
        Properties valVi = loadProperties("ValidationMessages.properties");
        Properties valEn = loadProperties("ValidationMessages_en.properties");
        Properties msgVi = loadProperties("messages.properties");
        Properties msgEn = loadProperties("messages_en.properties");

        assertThat(valVi.stringPropertyNames()).containsExactlyInAnyOrderElementsOf(valEn.stringPropertyNames());
        assertThat(msgVi.stringPropertyNames()).containsExactlyInAnyOrderElementsOf(msgEn.stringPropertyNames());

        assertBundleValuesClean("ValidationMessages.properties", valVi, false);
        assertBundleValuesClean("ValidationMessages_en.properties", valEn, false);
        assertBundleValuesClean("messages.properties", msgVi, true);
        assertBundleValuesClean("messages_en.properties", msgEn, true);

        assertPlaceholderParity("ValidationMessages", valVi, valEn);
        assertPlaceholderParity("messages", msgVi, msgEn);
    }

    @Test
    void allMessageKeysReferencedInJavaCodeExistInBothApplicationBundles() throws IOException {
        Properties msgVi = loadProperties("messages.properties");
        Properties msgEn = loadProperties("messages_en.properties");

        Path mainJavaDir = Files.exists(Path.of("src/main/java"))
                ? Path.of("src/main/java")
                : Path.of("backend/src/main/java");
        assertThat(Files.isDirectory(mainJavaDir)).isTrue();

        java.util.regex.Pattern keyPattern = java.util.regex.Pattern.compile("\"(error|response|device)\\.[A-Za-z0-9_.]+\"");
        Set<String> referencedKeys = new HashSet<>();
        try (Stream<Path> paths = Files.walk(mainJavaDir)) {
            for (Path file : paths.filter(p -> p.toString().endsWith(".java")).toList()) {
                String content = Files.readString(file, StandardCharsets.UTF_8);
                Matcher matcher = keyPattern.matcher(content);
                while (matcher.find()) {
                    String literal = matcher.group();
                    referencedKeys.add(literal.substring(1, literal.length() - 1));
                }
            }
        }

        assertThat(referencedKeys).isNotEmpty();
        for (String key : referencedKeys) {
            assertThat(msgVi.getProperty(key))
                    .as("messages.properties missing key '%s' referenced in Java source", key)
                    .isNotBlank();
            assertThat(msgEn.getProperty(key))
                    .as("messages_en.properties missing key '%s' referenced in Java source", key)
                    .isNotBlank();
        }
    }

    private void assertPlaceholderParity(String bundleName, Properties vi, Properties en) {
        java.util.regex.Pattern placeholderPattern = java.util.regex.Pattern.compile("\\{[A-Za-z0-9_]+\\}");
        for (String key : vi.stringPropertyNames()) {
            Set<String> viPlaceholders = extractPlaceholders(placeholderPattern, vi.getProperty(key));
            Set<String> enPlaceholders = extractPlaceholders(placeholderPattern, en.getProperty(key));
            assertThat(enPlaceholders)
                    .as("%s[%s] placeholder mismatch between vi and en", bundleName, key)
                    .isEqualTo(viPlaceholders);
        }
    }

    private Set<String> extractPlaceholders(java.util.regex.Pattern pattern, String text) {
        Set<String> placeholders = new HashSet<>();
        Matcher matcher = pattern.matcher(text);
        while (matcher.find()) {
            placeholders.add(matcher.group());
        }
        return placeholders;
    }

    @Test
    void allRequestDtosAndCustomConstraintsUseExternalizedKeysPresentInAllValidationBundles() throws IOException {
        Properties valVi = loadProperties("ValidationMessages.properties");
        Properties valEn = loadProperties("ValidationMessages_en.properties");

        for (Class<?> dtoClass : REQUEST_DTOS) {
            for (RecordComponent component : dtoClass.getRecordComponents()) {
                for (Annotation annotation : component.getAnnotations()) {
                    if (!VALIDATION_ANNOTATIONS.contains(annotation.annotationType())) {
                        continue;
                    }
                    String message = readAnnotationMessage(annotation);
                    String location = dtoClass.getSimpleName() + "." + component.getName()
                            + "@" + annotation.annotationType().getSimpleName();

                    assertThat(message)
                            .as("message on %s must use {key} format instead of hardcoded text", location)
                            .startsWith("{")
                            .endsWith("}");

                    String key = message.substring(1, message.length() - 1);
                    assertThat(valVi.getProperty(key))
                            .as("Vietnamese bundle missing key '%s' for %s", key, location)
                            .isNotBlank();
                    assertThat(valEn.getProperty(key))
                            .as("English bundle missing key '%s' for %s", key, location)
                            .isNotBlank();
                }
            }
        }
    }

    @Test
    void allErrorCodesHaveEntriesInBothApplicationMessageBundles() throws IOException {
        Properties msgVi = loadProperties("messages.properties");
        Properties msgEn = loadProperties("messages_en.properties");

        for (ErrorCode errorCode : ErrorCode.values()) {
            String key = errorCode.getMessageKey();
            assertThat(msgVi.getProperty(key)).as("messages.properties missing %s", key).isNotBlank();
            assertThat(msgEn.getProperty(key)).as("messages_en.properties missing %s", key).isNotBlank();
        }
    }

    private Properties loadProperties(String resourceName) throws IOException {
        Properties props = new Properties();
        try (InputStream is = getClass().getClassLoader().getResourceAsStream(resourceName)) {
            assertThat(is).as("Classpath resource %s should exist", resourceName).isNotNull();
            try (InputStreamReader reader = new InputStreamReader(is, StandardCharsets.UTF_8)) {
                props.load(reader);
            }
        }
        return props;
    }

    private void assertBundleValuesClean(String bundleName, Properties props, boolean checkSingleQuotes) {
        for (String key : props.stringPropertyNames()) {
            String value = props.getProperty(key);
            assertThat(value).as("%s[%s] must not be blank", bundleName, key).isNotBlank();

            if (checkSingleQuotes) {
                assertThat(value)
                        .as("%s[%s] must avoid unescaped apostrophes that break MessageFormat", bundleName, key)
                        .doesNotContain("'");
            }

            String lower = value.toLowerCase(Locale.ROOT);
            for (String term : DISALLOWED_TECHNICAL_TERMS) {
                assertThat(lower)
                        .as("%s[%s] must not expose technical term '%s'", bundleName, key, term)
                        .doesNotContain(term);
            }
            assertThat(lower)
                    .as("%s[%s] must not expose technical word 'token'", bundleName, key)
                    .doesNotMatch(".*\\btoken\\b.*");
        }
    }

    private String readAnnotationMessage(Annotation annotation) {
        try {
            return (String) annotation.annotationType().getMethod("message").invoke(annotation);
        } catch (ReflectiveOperationException ex) {
            throw new IllegalStateException("Failed to read message() from " + annotation.annotationType(), ex);
        }
    }
}
