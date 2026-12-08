package org.awaydays.usermanagementservice;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.badRequest;
import static com.github.tomakehurst.wiremock.client.WireMock.containing;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.noContent;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.put;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.options;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.github.tomakehurst.wiremock.WireMockServer;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;

import org.awaydays.usermanagementservice.component.UsernameValidator;
import org.awaydays.usermanagementservice.model.Profile;
import org.awaydays.usermanagementservice.model.Tenant;
import org.awaydays.usermanagementservice.repository.AccountRepository;
import org.awaydays.usermanagementservice.service.AccountService;
import org.awaydays.usermanagementservice.service.TenantService;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.web.server.ResponseStatusException;

import tools.jackson.databind.ObjectMapper;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@ExtendWith(OutputCaptureExtension.class)
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
            "DATABASE_URL=jdbc:tc:postgresql:17.12-bookworm:///user_management",
            "user_db_password=test",
            "identity_client_secret=test",
            "management.opentelemetry.tracing.export.otlp.enabled=false"
        })
class ManagementIntegrationTest {
    private static final WireMockServer IDENTITY = new WireMockServer(options().dynamicPort());
    private static final String TOKEN_PATH = "/realms/away-days/protocol/openid-connect/token";
    private static final String USERS_PATH = "/admin/realms/away-days/users";

    @Autowired private AccountRepository accountRepository;
    @Autowired private AccountService accounts;
    @Autowired private ObjectMapper json;
    @LocalServerPort private int port;
    @Autowired private TenantService tenants;
    @Autowired private UsernameValidator usernames;

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        IDENTITY.start();
        registry.add("KEYCLOAK_URL", IDENTITY::baseUrl);
    }

    @AfterAll
    static void closeIdentity() {
        IDENTITY.stop();
    }

    @ParameterizedTest
    @ValueSource(strings = {"Administrator", "anna.m-2_5", "a+b@example.org", "A"})
    void acceptsPlainAndEmailUsernames(String username) {
        // GIVEN
        // STUB
        // WHEN
        boolean accepted = usernames.accepts(username);
        // THEN
        assertThat(accepted).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "a b", "a@invalid@", "a+b", "a/b"})
    void rejectsMalformedUsernames(String username) {
        // GIVEN
        // STUB
        // WHEN
        boolean accepted = usernames.accepts(username);
        // THEN
        assertThat(accepted).isFalse();
    }

    @Test
    void repeatProvisioningPreservesTheExistingAccount() {
        // GIVEN
        tenants.ensureSystem();
        UUID id = UUID.randomUUID();
        UUID subject = UUID.randomUUID();
        String username = "existing-admin";
        Profile profile =
                new Profile(
                        username,
                        null,
                        null,
                        "Director",
                        null,
                        null,
                        Set.of(Profile.Role.SYSTEM_ADMINISTRATOR),
                        Tenant.SYSTEM_ID);
        accountRepository.reserve(id, profile);
        accountRepository.activate(id, subject);
        // STUB
        IDENTITY.stubFor(
                post(urlEqualTo(TOKEN_PATH))
                        .willReturn(okJson("{\"access_token\":\"test-token\"}")));
        IDENTITY.stubFor(
                get(urlPathEqualTo(USERS_PATH))
                        .withQueryParam("username", equalTo(username))
                        .willReturn(
                                okJson(json.writeValueAsString(List.of(Map.of("id", subject))))));
        // WHEN
        var result = accounts.bootstrap(username, "unused-password");
        // THEN
        assertThat(result).isEqualTo(AccountService.BootstrapStatus.READY);
        assertThat(accounts.get(id).profile()).isEqualTo(profile);
        IDENTITY.verify(
                0, postRequestedFor(urlEqualTo(USERS_PATH)).withRequestBody(containing(username)));
    }

    @Test
    void systemTenantSurvivesDeletionAttempt() {
        // GIVEN
        tenants.ensureSystem();
        // STUB
        // WHEN
        // THEN
        assertThatThrownBy(() -> tenants.delete(Tenant.SYSTEM_ID))
                .isInstanceOf(ResponseStatusException.class);
        assertThat(tenants.get(Tenant.SYSTEM_ID).name()).isEqualTo("SYSTEM");
    }

    @Test
    void checksCurrentAdministratorPrivilegeForEveryRequest() throws Exception {
        // GIVEN
        tenants.ensureSystem();
        UUID subject = UUID.randomUUID();
        UUID id = UUID.randomUUID();
        var other = tenants.create("Operations");
        Profile admin =
                new Profile(
                        "signed-in-user",
                        null,
                        null,
                        null,
                        null,
                        null,
                        Set.of(Profile.Role.SYSTEM_ADMINISTRATOR),
                        other.id());
        accountRepository.reserve(id, admin);
        accountRepository.activate(id, subject);
        String token = signedToken(subject, "admin-ui");
        HttpClient http = HttpClient.newHttpClient();
        var request =
                HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/me"))
                        .header("Authorization", "Bearer " + token)
                        .build();
        // STUB
        // WHEN
        var allowed = http.send(request, HttpResponse.BodyHandlers.ofString());
        var missing =
                http.send(
                        HttpRequest.newBuilder(
                                        URI.create(
                                                "http://localhost:"
                                                        + port
                                                        + "/api/accounts/"
                                                        + UUID.randomUUID()))
                                .header("Authorization", "Bearer " + token)
                                .build(),
                        HttpResponse.BodyHandlers.discarding());
        accounts.edit(
                id,
                new Profile(admin.username(), null, null, null, null, null, Set.of(), other.id()));
        var denied = http.send(request, HttpResponse.BodyHandlers.discarding());
        var repeat = accounts.bootstrap(admin.username(), "unused-password");
        // THEN
        assertThat(allowed.statusCode()).isEqualTo(200);
        assertThat(json.readTree(allowed.body()).path("username").asString())
                .isEqualTo(admin.username());
        assertThat(missing.statusCode()).isEqualTo(404);
        assertThat(denied.statusCode()).isEqualTo(403);
        assertThat(repeat).isEqualTo(AccountService.BootstrapStatus.CONFLICT);
        assertThat(accounts.get(id).profile().roles()).isEmpty();
    }

    @Test
    void rejectedCreationKeepsThePasswordOutOfLogsAndResponses(CapturedOutput output)
            throws Exception {
        // GIVEN
        String username = "rejected-account";
        String password = UUID.randomUUID().toString();
        String token = signedToken(UUID.randomUUID(), "general-data");
        var request =
                HttpRequest.newBuilder(
                                URI.create(
                                        "http://localhost:"
                                                + port
                                                + "/internal/bootstrap/administrator"))
                        .header("Authorization", "Bearer " + token)
                        .header("Content-Type", "application/json")
                        .PUT(
                                HttpRequest.BodyPublishers.ofString(
                                        json.writeValueAsString(
                                                Map.of(
                                                        "username",
                                                        username,
                                                        "password",
                                                        password))))
                        .build();
        // STUB
        IDENTITY.stubFor(
                post(urlEqualTo(TOKEN_PATH))
                        .willReturn(okJson("{\"access_token\":\"test-token\"}")));
        IDENTITY.stubFor(
                get(urlPathEqualTo(USERS_PATH))
                        .withQueryParam("username", equalTo(username))
                        .willReturn(okJson("[]")));
        IDENTITY.stubFor(post(urlEqualTo(USERS_PATH)).willReturn(badRequest().withBody(password)));
        // WHEN
        var response =
                HttpClient.newHttpClient().send(request, HttpResponse.BodyHandlers.ofString());
        // THEN
        assertThat(response.statusCode()).isEqualTo(400);
        assertThat(accountRepository.byUsername(username)).isEmpty();
        assertThat(response.body()).doesNotContain(password);
        assertThat(output.getAll()).doesNotContain(password);
    }

    @Test
    void interruptedRenameResumesWithTheRequestedProfile() {
        // GIVEN
        var tenant = tenants.create("Recovery");
        var before =
                new Profile("before-retry", null, null, null, null, null, Set.of(), tenant.id());
        var after =
                new Profile(
                        "after-retry", null, null, "Planner", null, null, Set.of(), tenant.id());
        UUID id = UUID.randomUUID();
        UUID subject = UUID.randomUUID();
        accountRepository.reserve(id, before);
        accountRepository.activate(id, subject);
        String identityPath = USERS_PATH + "/" + subject;
        // STUB
        IDENTITY.stubFor(
                post(urlEqualTo(TOKEN_PATH))
                        .willReturn(okJson("{\"access_token\":\"test-token\"}")));
        IDENTITY.stubFor(put(urlEqualTo(identityPath)).willReturn(aResponse().withStatus(503)));
        // WHEN
        assertThatThrownBy(() -> accounts.edit(id, after))
                .isInstanceOf(feign.FeignException.ServiceUnavailable.class);
        IDENTITY.stubFor(put(urlEqualTo(identityPath)).willReturn(noContent()));
        accounts.resumeChanges();
        // THEN
        assertThat(accounts.get(id).profile()).isEqualTo(after);
        assertThat(accountRepository.unfinishedChanges()).isEmpty();
    }

    private String signedToken(UUID subject, String client) throws Exception {
        var key = new RSAKeyGenerator(2048).keyID(UUID.randomUUID().toString()).generate();
        IDENTITY.stubFor(
                get(urlEqualTo("/realms/away-days/protocol/openid-connect/certs"))
                        .willReturn(
                                okJson(
                                        json.writeValueAsString(
                                                Map.of(
                                                        "keys",
                                                        List.of(
                                                                key.toPublicJWK()
                                                                        .toJSONObject()))))));
        var jwt =
                new SignedJWT(
                        new JWSHeader.Builder(JWSAlgorithm.RS256).keyID(key.getKeyID()).build(),
                        new JWTClaimsSet.Builder()
                                .subject(subject.toString())
                                .issuer(IDENTITY.baseUrl() + "/realms/away-days")
                                .audience("user-management")
                                .claim("azp", client)
                                .expirationTime(Date.from(Instant.now().plusSeconds(120)))
                                .build());
        jwt.sign(new RSASSASigner(key));
        return jwt.serialize();
    }
}
