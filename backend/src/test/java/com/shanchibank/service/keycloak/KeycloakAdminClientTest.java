package com.shanchibank.service.keycloak;

import com.shanchibank.config.AppProperties;
import com.shanchibank.exception.ApiException;
import com.shanchibank.exception.ErrorCode;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withNoContent;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class KeycloakAdminClientTest {

    @Test
    void revokeOtherUserSessionsQuietlyDeletesOnlyOtherSessions() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();

        AppProperties props = new AppProperties();
        props.getKeycloak().setServerUrl("http://localhost:8180");
        props.getKeycloak().setRealm("shanchi_realm");

        KeycloakServiceAccountTokenProvider tokenProvider = mock(KeycloakServiceAccountTokenProvider.class);
        when(tokenProvider.getAccessToken()).thenReturn("svc-token");

        KeycloakAdminClient adminClient = new KeycloakAdminClient(builder.build(), props, tokenProvider);

        UUID kcUserId = UUID.randomUUID();
        server.expect(requestTo("http://localhost:8180/admin/realms/shanchi_realm/users/" + kcUserId + "/sessions"))
                .andExpect(method(HttpMethod.GET))
                .andExpect(header("Authorization", "Bearer svc-token"))
                .andRespond(withSuccess(
                        "[{\"id\":\"sid-old-1\"},{\"id\":\"sid-current\"},{\"id\":\"sid-old-2\"}]",
                        MediaType.APPLICATION_JSON
                ));
        server.expect(requestTo("http://localhost:8180/admin/realms/shanchi_realm/sessions/sid-old-1"))
                .andExpect(method(HttpMethod.DELETE))
                .andExpect(header("Authorization", "Bearer svc-token"))
                .andRespond(withNoContent());
        server.expect(requestTo("http://localhost:8180/admin/realms/shanchi_realm/sessions/sid-old-2"))
                .andExpect(method(HttpMethod.DELETE))
                .andExpect(header("Authorization", "Bearer svc-token"))
                .andRespond(withNoContent());

        List<String> revoked = adminClient.revokeOtherUserSessionsQuietly(kcUserId, "sid-current");

        assertThat(revoked).containsExactly("sid-old-1", "sid-old-2");
        server.verify();
    }

    @Test
    void adminFailuresReturnSanitizedMessagesWithoutTechnologyNames() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();

        AppProperties props = new AppProperties();
        props.getKeycloak().setServerUrl("http://localhost:8180");
        props.getKeycloak().setRealm("shanchi_realm");

        KeycloakServiceAccountTokenProvider tokenProvider = mock(KeycloakServiceAccountTokenProvider.class);
        when(tokenProvider.getAccessToken()).thenReturn("svc-token");

        KeycloakAdminClient adminClient = new KeycloakAdminClient(builder.build(), props, tokenProvider);

        UUID kcUserId = UUID.randomUUID();
        server.expect(requestTo("http://localhost:8180/admin/realms/shanchi_realm/roles/CUSTOMER"))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("{}", MediaType.APPLICATION_JSON));

        assertThatThrownBy(() -> adminClient.assignRealmRole(kcUserId, "CUSTOMER"))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> {
                    ApiException apiEx = (ApiException) ex;
                    assertThat(apiEx.getErrorCode()).isEqualTo(ErrorCode.KEYCLOAK_ROLE_NOT_FOUND);
                    assertThat(apiEx.getMessage().toLowerCase()).doesNotContain("keycloak").doesNotContain("role");
                });

        server.reset();
        server.expect(requestTo("http://localhost:8180/admin/realms/shanchi_realm/users?username=0912345678&exact=true"))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withStatus(HttpStatus.BAD_GATEWAY).body("upstream error"));

        assertThatThrownBy(() -> adminClient.findUserByUsername("0912345678"))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> {
                    ApiException apiEx = (ApiException) ex;
                    assertThat(apiEx.getErrorCode()).isEqualTo(ErrorCode.KEYCLOAK_ADMIN_ERROR);
                    assertThat(apiEx.getMessage().toLowerCase()).doesNotContain("keycloak").doesNotContain("admin api");
                });
        server.verify();
    }
}
