package com.shanchibank.i18n;

import com.shanchibank.exception.ApiException;
import org.springframework.context.MessageSource;
import org.springframework.context.NoSuchMessageException;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.context.support.ResourceBundleMessageSource;

import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.function.Supplier;

/**
 * Resolves user-facing messages from configured Spring {@link MessageSource} bundles
 * using the active request locale.
 */
public class MessageResolver {

    private final MessageSource messageSource;
    private final Supplier<Locale> localeSupplier;

    public MessageResolver(MessageSource messageSource) {
        this(messageSource, LocaleContextHolder::getLocale);
    }

    private MessageResolver(MessageSource messageSource, Supplier<Locale> localeSupplier) {
        this.messageSource = messageSource;
        this.localeSupplier = localeSupplier;
    }

    /**
     * Creates a standalone resolver pinned to the default Vietnamese bundle ({@link Locale#ROOT})
     * for unit tests executed without a Spring web context.
     */
    public static MessageResolver defaultResolver() {
        return forLocale(Locale.ROOT);
    }

    /**
     * Creates a standalone resolver pinned to a fixed {@link Locale}.
     */
    public static MessageResolver forLocale(Locale locale) {
        ResourceBundleMessageSource source = new ResourceBundleMessageSource();
        source.setBasenames("ValidationMessages", "messages");
        source.setDefaultEncoding(StandardCharsets.UTF_8.name());
        source.setFallbackToSystemLocale(false);
        return new MessageResolver(source, () -> locale);
    }

    public String get(String key, Object... args) {
        if (key == null || key.isBlank()) {
            return "";
        }
        Locale locale = localeSupplier.get();
        try {
            return messageSource.getMessage(key, args, locale);
        } catch (NoSuchMessageException ex) {
            return MessageCatalog.get(key, args);
        }
    }

    public String resolve(ApiException ex) {
        if (ex.getMessageKey() != null && !ex.getMessageKey().isBlank()) {
            return get(ex.getMessageKey(), ex.getMessageArgs());
        }
        if (ex.getMessage() != null && !ex.getMessage().isBlank()) {
            return ex.getMessage();
        }
        return get(ex.getErrorCode().getMessageKey());
    }
}
