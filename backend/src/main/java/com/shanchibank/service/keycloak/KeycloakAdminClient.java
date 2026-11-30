package com.shanchibank.service.keycloak;

import com.shanchibank.config.AppProperties;
import com.shanchibank.exception.ApiException;
import com.shanchibank.exception.ErrorCode;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;

/**
 * Calls Keycloak Admin REST API using the Backend's client_credentials service-account token.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class KeycloakAdminClient {

    private final RestClient keycloakRestClient;
    private final AppProperties appProperties;
    private final KeycloakServiceAccountTokenProvider tokenProvider;

    public Optional<KeycloakUserRepresentation> findUserByUsername(String username) {
        return withServiceToken(token -> {
            List<KeycloakUserRepresentation> users = keycloakRestClient.get()
                    .uri(appProperties.getKeycloak().adminUsersEndpoint() + "?username={username}&exact=true", username)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                    .retrieve()
                    .body(new ParameterizedTypeReference<>() {});
            if (users == null || users.isEmpty()) {
                return Optional.empty();
            }
            return Optional.of(users.getFirst());
        });
    }

    public UUID createUser(String phoneNumber, String rawPassword, String pinCodeHash) {
        if (findUserByUsername(phoneNumber).isPresent()) {
            throw new ApiException(ErrorCode.PHONE_ALREADY_REGISTERED);
        }

        Map<String, Object> payload = Map.of(
                "username", phoneNumber,
                "enabled", true,
                "attributes", Map.of("pin_code_hash", List.of(pinCodeHash)),
                "credentials", List.of(Map.of(
                        "type", "password",
                        "value", rawPassword,
                        "temporary", false
                ))
        );

        UUID keycloakUserId = withServiceToken(token -> {
            ResponseEntity<Void> response = keycloakRestClient.post()
                    .uri(appProperties.getKeycloak().adminUsersEndpoint())
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(payload)
                    .retrieve()
                    .toBodilessEntity();

            URI location = response.getHeaders().getLocation();
            if (location != null) {
                String path = location.getPath();
                int idx = path.lastIndexOf('/');
                if (idx >= 0 && idx < path.length() - 1) {
                    return UUID.fromString(path.substring(idx + 1));
                }
            }
            return findUserByUsername(phoneNumber)
                    .map(u -> UUID.fromString(u.id()))
                    .orElseThrow(() -> new ApiException(ErrorCode.KEYCLOAK_USER_CREATE_ERROR));
        });

        try {
            assignRealmRole(keycloakUserId, appProperties.getKeycloak().getDefaultRole());
            return keycloakUserId;
        } catch (RuntimeException ex) {
            deleteUserQuietly(keycloakUserId);
            throw ex;
        }
    }

    public void assignRealmRole(UUID keycloakUserId, String roleName) {
        withServiceToken(token -> {
            Map<String, Object> role = keycloakRestClient.get()
                    .uri(appProperties.getKeycloak().adminRolesEndpoint() + "/{roleName}", roleName)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                    .retrieve()
                    .body(new ParameterizedTypeReference<>() {});

            if (role == null || role.get("id") == null) {
                throw new ApiException(
                        ErrorCode.KEYCLOAK_ROLE_NOT_FOUND,
                        "Không tìm thấy role '" + roleName + "' trên Keycloak"
                );
            }

            keycloakRestClient.post()
                    .uri(appProperties.getKeycloak().adminUsersEndpoint() + "/{id}/role-mappings/realm", keycloakUserId)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(List.of(role))
                    .retrieve()
                    .toBodilessEntity();
            return null;
        });
    }

    public void resetPassword(UUID keycloakUserId, String newPassword) {
        Map<String, Object> payload = Map.of(
                "type", "password",
                "value", newPassword,
                "temporary", false
        );

        withServiceToken(token -> {
            keycloakRestClient.put()
                    .uri(appProperties.getKeycloak().adminUsersEndpoint() + "/{id}/reset-password", keycloakUserId)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(payload)
                    .retrieve()
                    .toBodilessEntity();
            return null;
        });
    }

    public List<String> revokeOtherUserSessionsQuietly(UUID keycloakUserId, String keepSessionId) {
        if (keycloakUserId == null || keepSessionId == null || keepSessionId.isBlank()) {
            return List.of();
        }
        List<String> revokedSessionIds = new ArrayList<>();
        try {
            List<KeycloakUserSessionRepresentation> sessions = withServiceToken(token ->
                    keycloakRestClient.get()
                            .uri(appProperties.getKeycloak().adminUsersEndpoint() + "/{id}/sessions", keycloakUserId)
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                            .retrieve()
                            .body(new ParameterizedTypeReference<>() {})
            );
            if (sessions == null || sessions.isEmpty()) {
                return List.of();
            }
            for (KeycloakUserSessionRepresentation session : sessions) {
                String sid = session.id();
                if (sid == null || sid.isBlank() || sid.equals(keepSessionId)) {
                    continue;
                }
                revokedSessionIds.add(sid);
                try {
                    withServiceToken(token -> {
                        keycloakRestClient.delete()
                                .uri(appProperties.getKeycloak().adminSessionsEndpoint() + "/{sessionId}", sid)
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                                .retrieve()
                                .toBodilessEntity();
                        return null;
                    });
                } catch (Exception ex) {
                    log.warn("Failed to revoke Keycloak session {} for user {}", sid, keycloakUserId, ex);
                }
            }
        } catch (Exception ex) {
            log.warn("Failed to list/revoke other Keycloak sessions for user {}", keycloakUserId, ex);
        }
        return revokedSessionIds;
    }

    public void deleteUserQuietly(UUID keycloakUserId) {
        if (keycloakUserId == null) {
            return;
        }
        try {
            withServiceToken(token -> {
                keycloakRestClient.delete()
                        .uri(appProperties.getKeycloak().adminUsersEndpoint() + "/{id}", keycloakUserId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .retrieve()
                        .toBodilessEntity();
                return null;
            });
            log.info("Compensated by deleting Keycloak user {}", keycloakUserId);
        } catch (Exception ex) {
            log.error("Failed to compensate-delete Keycloak user {}", keycloakUserId, ex);
        }
    }

    private <T> T withServiceToken(Function<String, T> action) {
        String token = tokenProvider.getAccessToken();
        try {
            return action.apply(token);
        } catch (RestClientResponseException ex) {
            if (ex.getStatusCode().value() == 401) {
                log.warn("Keycloak Admin API returned 401; refreshing client_credentials token and retrying once");
                tokenProvider.invalidateToken();
                try {
                    return action.apply(tokenProvider.getAccessToken());
                } catch (RestClientResponseException retryEx) {
                    throw translateAdminException(retryEx);
                }
            }
            throw translateAdminException(ex);
        } catch (ApiException ex) {
            throw ex;
        } catch (Exception ex) {
            log.error("Error invoking Keycloak Admin API", ex);
            throw new ApiException(ErrorCode.KEYCLOAK_ADMIN_ERROR);
        }
    }

    private ApiException translateAdminException(RestClientResponseException ex) {
        int code = ex.getStatusCode().value();
        String body = ex.getResponseBodyAsString();
        log.warn("Keycloak Admin API error status={} body={}", code, body);
        if (code == 409) {
            return new ApiException(ErrorCode.PHONE_ALREADY_REGISTERED);
        }
        if (code == 400) {
            return new ApiException(ErrorCode.KEYCLOAK_VALIDATION_ERROR);
        }
        if (code == 403) {
            return new ApiException(ErrorCode.KEYCLOAK_FORBIDDEN);
        }
        return new ApiException(ErrorCode.KEYCLOAK_ADMIN_ERROR, "Lỗi từ hệ thống định danh Keycloak (" + code + ")");
    }
}
