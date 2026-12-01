package com.shanchibank.i18n;

import com.shanchibank.exception.ApiException;
import com.shanchibank.exception.ErrorCode;
import org.junit.jupiter.api.Test;

import java.util.Locale;

import static org.assertj.core.api.Assertions.assertThat;

class MessageCatalogTest {

    @Test
    void messageCatalogAlwaysReadsDefaultVietnameseBundleAndFormatsArgsSafely() {
        assertThat(MessageCatalog.get("error.INVALID_CREDENTIALS"))
                .isEqualTo("Số điện thoại hoặc mật khẩu chưa chính xác. Quý khách vui lòng kiểm tra lại.");
        assertThat(MessageCatalog.get("error.otp.invalid_remaining", 3))
                .isEqualTo("Mã xác thực OTP chưa chính xác. Quý khách còn 3 lần thử.");
        assertThat(MessageCatalog.get("non.existent.key")).isEqualTo("non.existent.key");
        assertThat(MessageCatalog.get("")).isEmpty();
        assertThat(MessageCatalog.get(null)).isEmpty();
        assertThat(MessageCatalog.containsKey("response.auth.loggedOut")).isTrue();
        assertThat(MessageCatalog.containsKey("missing.key")).isFalse();
        assertThat(MessageCatalog.containsKey(null)).isFalse();
    }

    @Test
    void messageResolverResolvesKeysAndApiExceptionsInConfiguredLocale() {
        MessageResolver viResolver = MessageResolver.defaultResolver();
        MessageResolver enResolver = MessageResolver.forLocale(Locale.ENGLISH);

        assertThat(viResolver.get("response.auth.loggedOut")).isEqualTo("Đăng xuất thành công.");
        assertThat(enResolver.get("response.auth.loggedOut")).isEqualTo("Signed out successfully.");
        assertThat(enResolver.get("")).isEmpty();
        assertThat(enResolver.get(null)).isEmpty();
        assertThat(enResolver.get("missing.key.fallback")).isEqualTo("missing.key.fallback");

        ApiException simple = new ApiException(ErrorCode.ACCOUNT_BLOCKED);
        assertThat(viResolver.resolve(simple)).containsIgnoringCase("tài khoản").doesNotContain("{", "}");
        assertThat(enResolver.resolve(simple)).contains("locked");

        ApiException parameterized = ApiException.of(ErrorCode.OTP_RATE_LIMIT_EXCEEDED, "error.otp.rate_limit_exceeded", 5);
        assertThat(viResolver.resolve(parameterized)).contains("5 lần trong 1 giờ");
        assertThat(enResolver.resolve(parameterized)).contains("more than 5 times in 1 hour");

        ApiException legacyCustom = new ApiException(ErrorCode.INTERNAL_ERROR, "Custom direct message");
        assertThat(enResolver.resolve(legacyCustom)).isEqualTo("Custom direct message");
    }
}
