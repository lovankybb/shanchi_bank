package com.shanchibank.exception;

import com.shanchibank.i18n.MessageCatalog;
import lombok.Getter;
import org.springframework.http.HttpStatus;

import java.util.Map;

@Getter
public class ApiException extends RuntimeException {

    private final ErrorCode errorCode;
    private final String messageKey;
    private final Object[] messageArgs;
    private final Map<String, Object> details;

    public ApiException(ErrorCode errorCode) {
        this(errorCode, errorCode.getMessageKey(), null, errorCode.getDefaultMessage(), null);
    }

    public ApiException(ErrorCode errorCode, String message) {
        this(errorCode, null, null, message, null);
    }

    public ApiException(ErrorCode errorCode, String message, Map<String, Object> details) {
        this(errorCode, null, null, message, details);
    }

    private ApiException(
            ErrorCode errorCode,
            String messageKey,
            Object[] messageArgs,
            String resolvedDefaultMessage,
            Map<String, Object> details
    ) {
        super(resolvedDefaultMessage);
        this.errorCode = errorCode;
        this.messageKey = messageKey;
        this.messageArgs = messageArgs != null ? messageArgs.clone() : new Object[0];
        this.details = details;
    }

    public static ApiException of(ErrorCode errorCode, String messageKey, Object... messageArgs) {
        String defaultMessage = MessageCatalog.get(messageKey, messageArgs);
        return new ApiException(errorCode, messageKey, messageArgs, defaultMessage, null);
    }

    public static ApiException ofWithDetails(
            ErrorCode errorCode,
            String messageKey,
            Map<String, Object> details,
            Object... messageArgs
    ) {
        String defaultMessage = MessageCatalog.get(messageKey, messageArgs);
        return new ApiException(errorCode, messageKey, messageArgs, defaultMessage, details);
    }

    public Object[] getMessageArgs() {
        return messageArgs.clone();
    }

    public HttpStatus getStatus() {
        return errorCode.getStatus();
    }
}
