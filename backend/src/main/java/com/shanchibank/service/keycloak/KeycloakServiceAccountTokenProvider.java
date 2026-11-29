package com.shanchibank.service.keycloak;

import com.shanchibank.config.AppProperties;
import com.shanchibank.exception.ApiException;
import com.shanchibank.exception.ErrorCode;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import java.time.Instant;
import java.util.concurrent.locks.ReentrantLock;

/**
 * Acquires and caches a Keycloak Service Account access token using OAuth2 Client Credentials flow.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class KeycloakServiceAccountTokenProvider {

    private static final long EXPIRY_BUFFER_SECONDS = 30L;

    private final RestClient keycloakRestClient;
    private final AppProperties appProperties;
    private final ReentrantLock lock = new ReentrantLock();

    private volatile String cachedAccessToken;
    private volatile Instant expiresAt = Instant.EPOCH;

    public String getAccessToken() {
        String token = cachedAccessToken;
        if (token != null && Instant.now().isBefore(expiresAt.minusSeconds(EXPIRY_BUFFER_SECONDS))) {
            return token;
        }

        lock.lock();
        try {
            if (cachedAccessToken != null && Instant.now().isBefore(expiresAt.minusSeconds(EXPIRY_BUFFER_SECONDS))) {
                return cachedAccessToken;
            }
            return refreshClientCredentialsToken();
        } finally {
            lock.unlock();
        }
    }

    public void invalidateToken() {
        lock.lock();
        try {
            this.cachedAccessToken = null;
            this.expiresAt = Instant.EPOCH;
        } finally {
            lock.unlock();
        }
    }

    private String refreshClientCredentialsToken() {
        AppProperties.Keycloak kc = appProperties.getKeycloak();
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("grant_type", "client_credentials");
        form.add("client_id", kc.getClientId());
        form.add("client_secret", kc.getClientSecret());

        try {
            KeycloakTokenResponse response = keycloakRestClient.post()
                    .uri(kc.tokenEndpoint())
                    .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                    .body(form)
                    .retrieve()
                    .body(KeycloakTokenResponse.class);

            if (response == null || response.accessToken() == null || response.accessToken().isBlank()) {
                throw new ApiException(
                        ErrorCode.KEYCLOAK_TOKEN_ERROR,
                        "Không nhận được access token client_credentials từ Keycloak"
                );
            }

            long expiresIn = response.expiresIn() != null ? response.expiresIn() : 300L;
            this.cachedAccessToken = response.accessToken();
            this.expiresAt = Instant.now().plusSeconds(Math.max(expiresIn, 30L));
            log.debug("Refreshed Keycloak client_credentials token for client '{}' (expiresIn={}s)", kc.getClientId(), expiresIn);
            return this.cachedAccessToken;
        } catch (RestClientResponseException ex) {
            log.error("Keycloak client_credentials exchange failed: status={} body={}", ex.getStatusCode(), ex.getResponseBodyAsString());
            throw new ApiException(ErrorCode.KEYCLOAK_CLIENT_CREDENTIALS_FAILED);
        } catch (ApiException ex) {
            throw ex;
        } catch (Exception ex) {
            log.error("Failed to connect to Keycloak for client_credentials token", ex);
            throw new ApiException(ErrorCode.KEYCLOAK_UNAVAILABLE);
        }
    }
}
