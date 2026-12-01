package com.shanchibank.exception;

import com.shanchibank.i18n.MessageResolver;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Locale;

import static org.assertj.core.api.Assertions.assertThat;

class ErrorCodeTest {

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
    void allUserFacingErrorMessagesExcludeInternalTechnologyTermsInAllLocales() {
        MessageResolver enResolver = MessageResolver.forLocale(Locale.ENGLISH);
        for (ErrorCode errorCode : ErrorCode.values()) {
            assertCleanMessage(errorCode.name() + " [vi]", errorCode.getDefaultMessage());
            assertCleanMessage(errorCode.name() + " [en]", enResolver.get(errorCode.getMessageKey()));
        }
    }

    private void assertCleanMessage(String label, String message) {
        assertThat(message)
                .as("message for %s", label)
                .isNotBlank()
                .doesNotContain("{", "}");

        String normalized = message.toLowerCase(Locale.ROOT);
        for (String term : DISALLOWED_TECHNICAL_TERMS) {
            assertThat(normalized)
                    .as("message for %s should not expose '%s'", label, term)
                    .doesNotContain(term);
        }
        assertThat(normalized)
                .as("message for %s should not expose technical word 'token'", label)
                .doesNotMatch(".*\\btoken\\b.*");
    }
}
