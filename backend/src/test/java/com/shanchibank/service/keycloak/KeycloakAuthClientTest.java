package com.shanchibank.service.keycloak;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.shanchibank.config.AppProperties;
import com.shanchibank.exception.ApiException;
import com.shanchibank.exception.ErrorCode;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withNoContent;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class KeycloakAuthClientTest {

    private KeycloakAuthClient createClient(MockRestServiceServer[] holder) {
        RestClient.Builder builder = RestClient.builder();
        holder[0] = MockRestServiceServer.bindTo(builder).build();

        AppProperties props = new AppProperties();
        props.getKeycloak().setServerUrl("http://localhost:8180");
        props.getKeycloak().setRealm("shanchi_realm");
        props.getKeycloak().setClientId("shanchi_be");
        props.getKeycloak().setClientSecret("secret-123");

        return new KeycloakAuthClient(builder.build(), props, new ObjectMapper());
    }

    @Test
    void authenticatesRefreshesAndLogsOutQuietly() {
        MockRestServiceServer[] holder = new MockRestServiceServer[1];
        KeycloakAuthClient client = createClient(holder);
        MockRestServiceServer server = holder[0];

        server.expect(requestTo("http://localhost:8180/realms/shanchi_realm/protocol/openid-connect/token"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(content().string(containsString("grant_type=password")))
                .andExpect(content().string(containsString("username=0912345678")))
                .andRespond(withSuccess(
                        "{\"access_token\":\"acc-1\",\"refresh_token\":\"ref-1\",\"expires_in\":300,\"refresh_expires_in\":1800,\"token_type\":\"Bearer\"}",
                        MediaType.APPLICATION_JSON
                ));

        KeycloakTokenResponse loginRes = client.authenticateWithPassword("0912345678", "StrongPass!1");
        assertThat(loginRes.accessToken()).isEqualTo("acc-1");
        assertThat(loginRes.refreshToken()).isEqualTo("ref-1");

        server.reset();
        server.expect(requestTo("http://localhost:8180/realms/shanchi_realm/protocol/openid-connect/token"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(content().string(containsString("grant_type=refresh_token")))
                .andRespond(withSuccess(
                        "{\"access_token\":\"acc-2\",\"refresh_token\":\"ref-2\",\"expires_in\":300,\"token_type\":\"Bearer\"}",
                        MediaType.APPLICATION_JSON
                ));

        KeycloakTokenResponse refreshRes = client.refreshToken("ref-1");
        assertThat(refreshRes.accessToken()).isEqualTo("acc-2");

        server.reset();
        server.expect(requestTo("http://localhost:8180/realms/shanchi_realm/protocol/openid-connect/logout"))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withNoContent());

        client.logoutQuietly("ref-2");
        client.logoutQuietly(" ");
        client.logoutQuietly(null);
        server.verify();
    }

    @Test
    void translatesKeycloakOAuthErrorsToSanitizedDomainErrorCodes() {
        MockRestServiceServer[] holder = new MockRestServiceServer[1];
        KeycloakAuthClient client = createClient(holder);
        MockRestServiceServer server = holder[0];
        String tokenUri = "http://localhost:8180/realms/shanchi_realm/protocol/openid-connect/token";

        server.expect(requestTo(tokenUri))
                .andRespond(withStatus(HttpStatus.UNAUTHORIZED)
                        .contentType(MediaType.APPLICATION_JSON)
                        .body("{\"error\":\"invalid_grant\",\"error_description\":\"Invalid user credentials\"}"));
        assertThatThrownBy(() -> client.authenticateWithPassword("0912345678", "wrong"))
                .isInstanceOf(ApiException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.INVALID_CREDENTIALS);

        server.reset();
        server.expect(requestTo(tokenUri))
                .andRespond(withStatus(HttpStatus.BAD_REQUEST)
                        .contentType(MediaType.APPLICATION_JSON)
                        .body("{\"error\":\"invalid_grant\",\"error_description\":\"Account disabled\"}"));
        assertThatThrownBy(() -> client.authenticateWithPassword("0912345678", "StrongPass!1"))
                .isInstanceOf(ApiException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.ACCOUNT_DISABLED);

        server.reset();
        server.expect(requestTo(tokenUri))
                .andRespond(withStatus(HttpStatus.BAD_REQUEST)
                        .contentType(MediaType.APPLICATION_JSON)
                        .body("{\"error\":\"invalid_grant\",\"error_description\":\"Session not active\"}"));
        assertThatThrownBy(() -> client.refreshToken("expired-ref"))
                .isInstanceOf(ApiException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.INVALID_REFRESH_TOKEN);

        server.reset();
        server.expect(requestTo(tokenUri))
                .andRespond(withStatus(HttpStatus.BAD_REQUEST)
                        .contentType(MediaType.APPLICATION_JSON)
                        .body("{\"error\":\"unauthorized_client\",\"error_description\":\"Direct access grants disabled\"}"));
        assertThatThrownBy(() -> client.authenticateWithPassword("0912345678", "StrongPass!1"))
                .isInstanceOf(ApiException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.KEYCLOAK_CLIENT_CONFIG_ERROR);

        server.reset();
        server.expect(requestTo(tokenUri))
                .andRespond(withSuccess("{\"expires_in\":300}", MediaType.APPLICATION_JSON));
        assertThatThrownBy(() -> client.authenticateWithPassword("0912345678", "StrongPass!1"))
                .isInstanceOf(ApiException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.KEYCLOAK_TOKEN_ERROR);

        server.reset();
        server.expect(requestTo(tokenUri))
                .andRespond(withStatus(HttpStatus.BAD_GATEWAY).body("non-json upstream error"));
        assertThatThrownBy(() -> client.authenticateWithPassword("0912345678", "StrongPass!1"))
                .isInstanceOf(ApiException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.KEYCLOAK_AUTH_ERROR);
    }
}
