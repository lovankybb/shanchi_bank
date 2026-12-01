package com.shanchibank.config;

import com.shanchibank.i18n.MessageResolver;
import org.springframework.context.MessageSource;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.LocaleResolver;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
import org.springframework.web.servlet.i18n.AcceptHeaderLocaleResolver;

import java.util.List;
import java.util.Locale;

/**
 * Configures HTTP request locale resolution via the {@code Accept-Language} header
 * (defaulting to Vietnamese) and registers {@link MessageResolver} for controllers,
 * services, and exception handling. Implementing {@link WebMvcConfigurer} ensures
 * {@code @WebMvcTest} slices pick up i18n support automatically.
 */
@Configuration
public class I18nConfig implements WebMvcConfigurer {

    private static final Locale DEFAULT_LOCALE = Locale.forLanguageTag("vi");

    @Bean
    public LocaleResolver localeResolver() {
        AcceptHeaderLocaleResolver resolver = new AcceptHeaderLocaleResolver();
        resolver.setDefaultLocale(DEFAULT_LOCALE);
        resolver.setSupportedLocales(List.of(
                DEFAULT_LOCALE,
                Locale.forLanguageTag("vi-VN"),
                Locale.ENGLISH,
                Locale.US,
                Locale.UK
        ));
        return resolver;
    }

    @Bean
    public MessageResolver messageResolver(MessageSource messageSource) {
        return new MessageResolver(messageSource);
    }
}
