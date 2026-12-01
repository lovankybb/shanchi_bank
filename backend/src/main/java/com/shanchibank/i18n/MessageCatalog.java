package com.shanchibank.i18n;

import java.text.MessageFormat;
import java.util.Locale;
import java.util.MissingResourceException;
import java.util.ResourceBundle;

/**
 * Static fallback catalog reading {@code messages.properties} directly using {@link Locale#ROOT}
 * (without JVM default-locale fallback), ensuring consistent Vietnamese messages when
 * {@link com.shanchibank.exception.ErrorCode} or {@link com.shanchibank.exception.ApiException}
 * is evaluated outside a Spring web context.
 */
public final class MessageCatalog {

    private static final String BUNDLE_NAME = "messages";
    private static final ResourceBundle.Control NO_FALLBACK_CONTROL =
            ResourceBundle.Control.getNoFallbackControl(ResourceBundle.Control.FORMAT_PROPERTIES);
    private static final ResourceBundle DEFAULT_BUNDLE =
            ResourceBundle.getBundle(BUNDLE_NAME, Locale.ROOT, NO_FALLBACK_CONTROL);

    private MessageCatalog() {
    }

    public static String get(String key, Object... args) {
        if (key == null || key.isBlank()) {
            return "";
        }
        String pattern;
        try {
            pattern = DEFAULT_BUNDLE.getString(key);
        } catch (MissingResourceException ex) {
            return key;
        }
        if (args == null || args.length == 0) {
            return pattern;
        }
        return new MessageFormat(pattern, Locale.ROOT).format(args);
    }

    public static boolean containsKey(String key) {
        return key != null && DEFAULT_BUNDLE.containsKey(key);
    }
}
