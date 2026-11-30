package com.shanchibank.service.keycloak;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

@JsonIgnoreProperties(ignoreUnknown = true)
public record KeycloakUserSessionRepresentation(
        String id,
        String username,
        String userId,
        String ipAddress,
        Long start,
        Long lastAccess
) {
}
