package com.shanchibank.exception;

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
            "request body"
    );

    @Test
    void allUserFacingErrorMessagesExcludeInternalTechnologyTerms() {
        for (ErrorCode errorCode : ErrorCode.values()) {
            String message = errorCode.getDefaultMessage();
            assertThat(message)
                    .as("defaultMessage for %s", errorCode.name())
                    .isNotBlank();

            String normalized = message.toLowerCase(Locale.ROOT);
            for (String term : DISALLOWED_TECHNICAL_TERMS) {
                assertThat(normalized)
                        .as("defaultMessage for %s should not expose '%s'", errorCode.name(), term)
                        .doesNotContain(term);
            }
        }
    }
}
