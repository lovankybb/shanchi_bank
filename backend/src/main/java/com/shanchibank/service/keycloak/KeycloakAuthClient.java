package com.shanchibank.service.keycloak;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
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

/**
 * Performs BFF OAuth2 token exchanges (password grant, refresh_token grant, logout)
 * with Keycloak as confidential client shanchi_be.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class KeycloakAuthClient {

    private final RestClient keycloakRestClient;
    private final AppProperties appProperties;
    private final ObjectMapper objectMapper;

    public KeycloakTokenResponse authenticateWithPassword(String phoneNumber, String password) {
        AppProperties.Keycloak kc = appProperties.getKeycloak();
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("grant_type", "password");
        form.add("client_id", kc.getClientId());
        form.add("client_secret", kc.getClientSecret());
        form.add("username", phoneNumber);
        form.add("password", password);
        form.add("scope", "openid profile");

        return executeTokenRequest(form, true);
    }

    public KeycloakTokenResponse refreshToken(String refreshToken) {
        AppProperties.Keycloak kc = appProperties.getKeycloak();
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("grant_type", "refresh_token");
        form.add("client_id", kc.getClientId());
        form.add("client_secret", kc.getClientSecret());
        form.add("refresh_token", refreshToken);

        return executeTokenRequest(form, false);
    }

    public void logoutQuietly(String refreshToken) {
        if (refreshToken == null || refreshToken.isBlank()) {
            return;
        }
        AppProperties.Keycloak kc = appProperties.getKeycloak();
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("client_id", kc.getClientId());
        form.add("client_secret", kc.getClientSecret());
        form.add("refresh_token", refreshToken);

        try {
            keycloakRestClient.post()
                    .uri(kc.logoutEndpoint())
                    .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                    .body(form)
                    .retrieve()
                    .toBodilessEntity();
        } catch (RestClientResponseException ex) {
            log.debug("Keycloak logout returned status={} (ignoring)", ex.getStatusCode());
        } catch (Exception ex) {
            log.warn("Keycloak logout failed", ex);
        }
    }

    private KeycloakTokenResponse executeTokenRequest(MultiValueMap<String, String> form, boolean isPasswordGrant) {
        AppProperties.Keycloak kc = appProperties.getKeycloak();
        try {
            KeycloakTokenResponse response = keycloakRestClient.post()
                    .uri(kc.tokenEndpoint())
                    .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                    .body(form)
                    .retrieve()
                    .body(KeycloakTokenResponse.class);

            if (response == null || response.accessToken() == null) {
                throw new ApiException(ErrorCode.KEYCLOAK_TOKEN_ERROR);
            }
            return response;
        } catch (RestClientResponseException ex) {
            throw translateTokenError(ex, isPasswordGrant);
        } catch (ApiException ex) {
            throw ex;
        } catch (Exception ex) {
            log.error("Failed calling Keycloak token endpoint", ex);
            throw new ApiException(ErrorCode.KEYCLOAK_UNAVAILABLE);
        }
    }

    private ApiException translateTokenError(RestClientResponseException ex, boolean isPasswordGrant) {
        String error = "";
        String description = "";
        try {
            JsonNode node = objectMapper.readTree(ex.getResponseBodyAsString());
            error = node.path("error").asText("");
            description = node.path("error_description").asText("");
        } catch (Exception ignored) {
            // Non-JSON error body
        }

        if ("unauthorized_client".equals(error)) {
            log.error("Keycloak client '{}' rejected grant (description: {})", appProperties.getKeycloak().getClientId(), description);
            return new ApiException(ErrorCode.KEYCLOAK_CLIENT_CONFIG_ERROR);
        }

        if ("invalid_grant".equals(error)) {
            if (description.toLowerCase().contains("disabled")) {
                return new ApiException(ErrorCode.ACCOUNT_DISABLED);
            }
            if (isPasswordGrant) {
                return new ApiException(ErrorCode.INVALID_CREDENTIALS);
            }
            return new ApiException(ErrorCode.INVALID_REFRESH_TOKEN);
        }

        log.warn("Keycloak token error status={} error={} description={}", ex.getStatusCode(), error, description);
        return new ApiException(ErrorCode.KEYCLOAK_AUTH_ERROR);
    }
}
