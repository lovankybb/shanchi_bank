package com.shanchibank.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.ArrayList;
import java.util.List;

@Data
@ConfigurationProperties(prefix = "app")
public class AppProperties {

    private Cors cors = new Cors();
    private Keycloak keycloak = new Keycloak();
    private Otp otp = new Otp();
    private Login login = new Login();

    @Data
    public static class Cors {
        private List<String> allowedOrigins = new ArrayList<>();
    }

    @Data
    public static class Keycloak {
        private String serverUrl;
        private String realm;
        private String clientId;
        private String clientSecret;
        private String defaultRole = "CUSTOMER";

        public String tokenEndpoint() {
            return serverUrl + "/realms/" + realm + "/protocol/openid-connect/token";
        }

        public String logoutEndpoint() {
            return serverUrl + "/realms/" + realm + "/protocol/openid-connect/logout";
        }

        public String adminUsersEndpoint() {
            return serverUrl + "/admin/realms/" + realm + "/users";
        }

        public String adminRolesEndpoint() {
            return serverUrl + "/admin/realms/" + realm + "/roles";
        }

        public String adminSessionsEndpoint() {
            return serverUrl + "/admin/realms/" + realm + "/sessions";
        }

        public String jwkSetEndpoint() {
            return serverUrl + "/realms/" + realm + "/protocol/openid-connect/certs";
        }
    }

    @Data
    public static class Otp {
        private long ttlSeconds = 300;
        private int maxVerifyAttempts = 5;
        private int hourlyRateLimit = 5;
        private boolean exposeDevCode = false;
        private String webotpDomain = "localhost";
    }

    @Data
    public static class Login {
        private int maxFailedAttempts = 10;
        private long lockoutSeconds = 900;
    }
}
