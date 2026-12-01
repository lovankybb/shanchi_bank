package com.shanchibank.service.keycloak;

import com.shanchibank.config.AppProperties;
import com.shanchibank.exception.ApiException;
import com.shanchibank.exception.ErrorCode;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.client.ExpectedCount.times;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;
import static org.springframework.http.HttpMethod.POST;

class KeycloakServiceAccountTokenProviderTest {

    @Test
    void acquiresAndCachesClientCredentialsTokenAndRefreshesOnInvalidate() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();

        AppProperties props = new AppProperties();
        props.getKeycloak().setServerUrl("http://localhost:8180");
        props.getKeycloak().setRealm("shanchi_realm");
        props.getKeycloak().setClientId("shanchi_be");
        props.getKeycloak().setClientSecret("secret-123");

        KeycloakServiceAccountTokenProvider provider =
                new KeycloakServiceAccountTokenProvider(builder.build(), props);

        server.expect(times(1), requestTo("http://localhost:8180/realms/shanchi_realm/protocol/openid-connect/token"))
                .andExpect(method(POST))
                .andExpect(content().string(containsString("grant_type=client_credentials")))
                .andExpect(content().string(containsString("client_id=shanchi_be")))
                .andExpect(content().string(containsString("client_secret=secret-123")))
                .andRespond(withSuccess(
                        "{\"access_token\":\"svc-tok-1\",\"expires_in\":300,\"token_type\":\"Bearer\"}",
                        MediaType.APPLICATION_JSON
                ));

        assertThat(provider.getAccessToken()).isEqualTo("svc-tok-1");
        // Second call uses cached token without hitting Keycloak again
        assertThat(provider.getAccessToken()).isEqualTo("svc-tok-1");
        server.verify();

        server.reset();
        server.expect(times(1), requestTo("http://localhost:8180/realms/shanchi_realm/protocol/openid-connect/token"))
                .andRespond(withSuccess(
                        "{\"access_token\":\"svc-tok-2\",\"expires_in\":300,\"token_type\":\"Bearer\"}",
                        MediaType.APPLICATION_JSON
                ));

        provider.invalidateToken();
        assertThat(provider.getAccessToken()).isEqualTo("svc-tok-2");
        server.verify();
    }

    @Test
    void missingAccessTokenThrowsSanitizedTokenError() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();

        AppProperties props = new AppProperties();
        props.getKeycloak().setServerUrl("http://localhost:8180");
        props.getKeycloak().setRealm("shanchi_realm");
        props.getKeycloak().setClientId("shanchi_be");
        props.getKeycloak().setClientSecret("secret-123");

        KeycloakServiceAccountTokenProvider provider =
                new KeycloakServiceAccountTokenProvider(builder.build(), props);

        server.expect(times(1), requestTo("http://localhost:8180/realms/shanchi_realm/protocol/openid-connect/token"))
                .andRespond(withSuccess("{\"expires_in\":300}", MediaType.APPLICATION_JSON));

        assertThatThrownBy(provider::getAccessToken)
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> {
                    ApiException apiEx = (ApiException) ex;
                    assertThat(apiEx.getErrorCode()).isEqualTo(ErrorCode.KEYCLOAK_TOKEN_ERROR);
                    assertThat(apiEx.getMessage().toLowerCase())
                            .doesNotContain("keycloak")
                            .doesNotContain("client_credentials")
                            .doesNotContain("token");
                });
        server.verify();
    }
}
