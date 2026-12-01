package com.shanchibank.exception;

import com.shanchibank.i18n.MessageCatalog;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

@Getter
@RequiredArgsConstructor
public enum ErrorCode {

    // Validation & Generic
    VALIDATION_ERROR(HttpStatus.BAD_REQUEST),
    INVALID_JSON(HttpStatus.BAD_REQUEST),
    FORBIDDEN(HttpStatus.FORBIDDEN),
    INTERNAL_ERROR(HttpStatus.INTERNAL_SERVER_ERROR),

    // Account, User & Device
    PHONE_ALREADY_REGISTERED(HttpStatus.CONFLICT),
    ACCOUNT_NUMBER_TAKEN(HttpStatus.CONFLICT),
    USER_NOT_FOUND(HttpStatus.NOT_FOUND),
    DEVICE_NOT_FOUND(HttpStatus.NOT_FOUND),
    ACCOUNT_BLOCKED(HttpStatus.FORBIDDEN),
    ACCOUNT_DISABLED(HttpStatus.FORBIDDEN),

    // Auth & Rate Limiting
    INVALID_CREDENTIALS(HttpStatus.UNAUTHORIZED),
    INVALID_REFRESH_TOKEN(HttpStatus.UNAUTHORIZED),
    DEVICE_NOT_TRUSTED(HttpStatus.UNAUTHORIZED),
    LOGIN_RATE_LIMITED(HttpStatus.TOO_MANY_REQUESTS),

    // OTP & Challenge
    CHALLENGE_EXPIRED(HttpStatus.BAD_REQUEST),
    INVALID_OTP(HttpStatus.BAD_REQUEST),
    OTP_MAX_ATTEMPTS(HttpStatus.TOO_MANY_REQUESTS),
    OTP_RATE_LIMIT_EXCEEDED(HttpStatus.TOO_MANY_REQUESTS),
    INVALID_PIN_CODE(HttpStatus.BAD_REQUEST),
    PIN_RATE_LIMITED(HttpStatus.TOO_MANY_REQUESTS),
    TRANSFER_CODE_NOT_READY(HttpStatus.BAD_REQUEST),
    INVALID_TRANSFER_CODE(HttpStatus.BAD_REQUEST),

    // Identity & Account Service Integration
    KEYCLOAK_TOKEN_ERROR(HttpStatus.BAD_GATEWAY),
    KEYCLOAK_CLIENT_CREDENTIALS_FAILED(HttpStatus.BAD_GATEWAY),
    KEYCLOAK_CLIENT_CONFIG_ERROR(HttpStatus.BAD_GATEWAY),
    KEYCLOAK_UNAVAILABLE(HttpStatus.BAD_GATEWAY),
    KEYCLOAK_USER_CREATE_ERROR(HttpStatus.BAD_GATEWAY),
    KEYCLOAK_ROLE_NOT_FOUND(HttpStatus.BAD_GATEWAY),
    KEYCLOAK_VALIDATION_ERROR(HttpStatus.BAD_REQUEST),
    KEYCLOAK_FORBIDDEN(HttpStatus.BAD_GATEWAY),
    KEYCLOAK_ADMIN_ERROR(HttpStatus.BAD_GATEWAY),
    KEYCLOAK_AUTH_ERROR(HttpStatus.BAD_GATEWAY);

    private final HttpStatus status;

    public String code() {
        return name();
    }

    public String getMessageKey() {
        return "error." + name();
    }

    public String getDefaultMessage() {
        return MessageCatalog.get(getMessageKey());
    }
}
