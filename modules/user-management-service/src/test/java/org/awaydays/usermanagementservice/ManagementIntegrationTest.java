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

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.github.tomakehurst.wiremock.WireMockServer;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;

import org.awaydays.commons.authorization.Privilege;
import org.awaydays.commons.authorization.Role;
import org.awaydays.commons.bootstrap.BootstrapCredentials;
import org.awaydays.commons.bootstrap.BootstrapStatus;
import org.awaydays.usermanagementservice.component.UsernameValidator;
import org.awaydays.usermanagementservice.controller.AccountsController.Create;
import org.awaydays.usermanagementservice.controller.TenantsController.Name;
import org.awaydays.usermanagementservice.model.Account;
import org.awaydays.usermanagementservice.model.Profile;
import org.awaydays.usermanagementservice.model.Tenant;
import org.awaydays.usermanagementservice.repository.AccountRepository;
import org.awaydays.usermanagementservice.service.AccountService;
import org.awaydays.usermanagementservice.service.TenantService;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.web.server.ResponseStatusException;

import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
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

@Import(AccountFixtures.class)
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
    private static final String ACCOUNTS = "/api/accounts";
    private static final String ADMIN_UI = "admin-ui";
    private static final String INITIAL_PASSWORD = "initial-passphrase";
    private static final String ME = "/api/me";
    private static final String TENANTS = "/api/tenants";
    private static final HttpClient HTTP = HttpClient.newHttpClient();
    private static final String BOOTSTRAP_CLIENT = "general-data";
    private static final UUID SYSTEM_SUBJECT = UUID.randomUUID();
    private static final WireMockServer IDENTITY = new WireMockServer(options().dynamicPort());
    private static final String TOKEN_PATH = "/realms/away-days/protocol/openid-connect/token";
    private static final String USERS_PATH = "/admin/realms/away-days/users";

    private static RSAKey signingKey;

    @Autowired private AccountFixtures accountFixtures;
    @Autowired private AccountRepository accountRepository;
    @Autowired private AccountService accountService;
    @Autowired private ObjectMapper objectMapper;
    @LocalServerPort private int port;
    @Autowired private TenantService tenantService;
    @Autowired private UsernameValidator usernameValidator;

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record AccountResponse(UUID id, String username, Set<Role> roles, Set<Privilege> privileges) {}

    @BeforeAll
    static void setUpIdentities(@Autowired AccountFixtures accountFixtures, @Autowired TenantService tenantService)
            throws Exception {
        signingKey = new RSAKeyGenerator(2048).keyID(UUID.randomUUID().toString()).generate();
        authenticate(UUID.randomUUID(), BOOTSTRAP_CLIENT);
        try {
            tenantService.ensureSystem();
            accountFixtures.activate(ProfileMother.completeExample(
                    "test-system-admin", Tenant.SYSTEM_ID, Role.SYSTEM_ADMINISTRATOR), SYSTEM_SUBJECT);
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        IDENTITY.start();
        registry.add("KEYCLOAK_URL", IDENTITY::baseUrl);
    }

    @AfterAll
    static void closeIdentity() {
        IDENTITY.stop();
    }

    @BeforeEach
    void signInSystemAdministrator() {
        authenticate(SYSTEM_SUBJECT, ADMIN_UI);
    }

    @AfterEach
    void clearAuthentication() {
        SecurityContextHolder.clearContext();
    }

    @ParameterizedTest
    @ValueSource(strings = {"Administrator", "anna.m-2_5", "a+b@example.org", "A"})
    void acceptsPlainAndEmailUsernames(String username) {
        // GIVEN
        // STUB
        // WHEN
        boolean accepted = usernameValidator.accepts(username);
        // THEN
        assertThat(accepted).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "a b", "a@invalid@", "a+b", "a/b"})
    void rejectsMalformedUsernames(String username) {
        // GIVEN
        // STUB
        // WHEN
        boolean accepted = usernameValidator.accepts(username);
        // THEN
        assertThat(accepted).isFalse();
    }

    @Test
    void repeatProvisioningPreservesTheExistingAccount() {
        // GIVEN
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
                        Set.of(Role.SYSTEM_ADMINISTRATOR),
                        Tenant.SYSTEM_ID);
        UUID id = accountFixtures.activate(profile, subject).id();
        // STUB
        IDENTITY.stubFor(
                post(urlEqualTo(TOKEN_PATH))
                        .willReturn(okJson("{\"access_token\":\"test-token\"}")));
        IDENTITY.stubFor(
                get(urlPathEqualTo(USERS_PATH))
                        .withQueryParam("username", equalTo(username))
                        .willReturn(
                                okJson(objectMapper.writeValueAsString(List.of(Map.of("id", subject))))));
        // WHEN
        authenticate(UUID.randomUUID(), BOOTSTRAP_CLIENT);
        var result = accountService.bootstrap(username, "unused-password");
        // THEN
        assertThat(result).isEqualTo(BootstrapStatus.READY);
        assertThat(accountRepository.findById(id).orElseThrow().getProfile()).isEqualTo(profile);
        IDENTITY.verify(
                0, postRequestedFor(urlEqualTo(USERS_PATH)).withRequestBody(containing(username)));
    }

    @Test
    void systemTenantSurvivesDeletionAttempt() {
        // GIVEN
        // STUB
        // WHEN
        // THEN
        assertThatThrownBy(() -> tenantService.delete(Tenant.SYSTEM_ID))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        error -> assertThat(error.getStatusCode()).isEqualTo(HttpStatus.CONFLICT));
        assertThat(tenantService.get(Tenant.SYSTEM_ID).name()).isEqualTo("SYSTEM");
    }

    @Test
    void checksCurrentAdministratorPrivilegeForEveryRequest() throws Exception {
        // GIVEN
        UUID subject = UUID.randomUUID();
        var other = tenantService.create("Operations");
        var admin = ProfileMother.completeExample("signed-in-user", other.id(), Role.SYSTEM_ADMINISTRATOR);
        UUID id = accountFixtures.activate(admin, subject).id();
        // STUB
        String token = signedToken(subject, ADMIN_UI);
        // WHEN
        var allowed = request(token, "GET", ME, null);
        var missing = request(token, "GET", ACCOUNTS + "/" + UUID.randomUUID(), null);
        var demoted = request(token, "PUT", ACCOUNTS + "/" + id,
                ProfileMother.completeExample(admin.username(), other.id()));
        var denied = request(token, "GET", ME, null);
        authenticate(UUID.randomUUID(), BOOTSTRAP_CLIENT);
        var repeat = accountService.bootstrap(admin.username(), "unused-password");
        // THEN
        assertThat(allowed.statusCode()).isEqualTo(200);
        assertThat(objectMapper.readValue(allowed.body(), AccountResponse.class).username())
                .isEqualTo(admin.username());
        assertThat(missing.statusCode()).isEqualTo(404);
        assertThat(demoted.statusCode()).isEqualTo(200);
        assertThat(denied.statusCode()).isEqualTo(403);
        assertThat(repeat).isEqualTo(BootstrapStatus.CONFLICT);
        assertThat(accountRepository.findById(id).orElseThrow().getProfile().roles()).isEmpty();
    }

    @Test
    void rejectedCreationKeepsThePasswordOutOfLogsAndResponses(CapturedOutput output)
            throws Exception {
        // GIVEN
        String username = "rejected-account";
        String password = UUID.randomUUID().toString();
        String token = signedToken(UUID.randomUUID(), BOOTSTRAP_CLIENT);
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
                                        objectMapper.writeValueAsString(
                                                new BootstrapCredentials(username, password))))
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
        var tenant = tenantService.create("Recovery");
        var before =
                new Profile("before-retry", null, null, null, null, null, Set.of(), tenant.id());
        var after =
                new Profile(
                        "after-retry", null, null, "Planner", null, null, Set.of(), tenant.id());
        UUID subject = UUID.randomUUID();
        UUID id = accountFixtures.activate(before, subject).id();
        String identityPath = USERS_PATH + "/" + subject;
        // STUB
        IDENTITY.stubFor(
                post(urlEqualTo(TOKEN_PATH))
                        .willReturn(okJson("{\"access_token\":\"test-token\"}")));
        IDENTITY.stubFor(put(urlEqualTo(identityPath)).willReturn(aResponse().withStatus(503)));
        // WHEN
        assertThatThrownBy(() -> accountService.edit(id, after))
                .isInstanceOf(feign.FeignException.ServiceUnavailable.class);
        IDENTITY.stubFor(put(urlEqualTo(identityPath)).willReturn(noContent()));
        accountService.resumeChanges();
        // THEN
        assertThat(accountService.get(id).profile()).isEqualTo(after);
        assertThat(accountRepository.unfinishedChanges()).isEmpty();
    }

    @Test
    void onlyTheBootstrapClientCanProvisionAndItCannotManageAccounts() throws Exception {
        // GIVEN
        String username = "must-not-be-provisioned";
        // STUB
        String adminToken = signedToken(SYSTEM_SUBJECT, ADMIN_UI);
        String bootstrapToken = signedToken(SYSTEM_SUBJECT, BOOTSTRAP_CLIENT);
        // WHEN
        var bootstrapDenied = request(adminToken, "PUT", "/internal/bootstrap/system", null);
        var managementDenied = request(bootstrapToken, "GET", ME, null);
        // THEN
        assertThat(bootstrapDenied.statusCode()).isEqualTo(403);
        assertThat(managementDenied.statusCode()).isEqualTo(403);
        assertThatThrownBy(tenantService::ensureSystem).isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> accountService.bootstrap(username, INITIAL_PASSWORD))
                .isInstanceOf(AccessDeniedException.class);
        authenticate(SYSTEM_SUBJECT, BOOTSTRAP_CLIENT);
        assertThatThrownBy(accountService::list).isInstanceOf(AccessDeniedException.class);
        assertThat(accountRepository.byUsername(username)).isEmpty();
    }

    @Nested
    class TenantAdministration {
        private Account administrator;
        private UUID administratorSubject;
        private Tenant tenant;
        private String token;

        @BeforeEach
        void signInTenantAdministrator() throws Exception {
            tenant = tenantService.create("Tenant " + UUID.randomUUID());
            administratorSubject = UUID.randomUUID();
            administrator = accountFixtures.activate(
                    ProfileMother.completeExample("admin-" + administratorSubject, tenant.id(), Role.TENANT_ADMINISTRATOR),
                    administratorSubject);
            token = signedToken(administratorSubject, ADMIN_UI);
        }

        @Test
        void directServiceCallsEnforceCurrentTenantAndPrivileges() {
            // GIVEN
            var other = tenantService.create("Other service tenant " + UUID.randomUUID());
            var promotion = ProfileMother.completeExample(
                    administrator.profile().username(), tenant.id(), Role.SYSTEM_ADMINISTRATOR);
            var revoked = ProfileMother.completeExample(administrator.profile().username(), tenant.id());
            // STUB
            authenticate(administratorSubject, ADMIN_UI);
            // WHEN
            var renamed = tenantService.rename(tenant.id(), "Own service tenant");
            // THEN
            assertThat(renamed.name()).isEqualTo("Own service tenant");
            assertThatThrownBy(() -> tenantService.rename(other.id(), "Forbidden"))
                    .isInstanceOf(AccessDeniedException.class);
            assertThatThrownBy(() -> tenantService.create("Forbidden"))
                    .isInstanceOf(AccessDeniedException.class);
            assertThatThrownBy(() -> accountService.edit(administrator.id(), promotion))
                    .isInstanceOf(AccessDeniedException.class);
            // WHEN
            accountService.edit(administrator.id(), revoked);
            // THEN
            assertThatThrownBy(() -> tenantService.rename(tenant.id(), "Revoked"))
                    .isInstanceOf(AccessDeniedException.class);
        }

        @Test
        void readsAndUpdatesOnlyAccountsAndSettingsInTheAssignedTenant() throws Exception {
            // GIVEN
            var other = tenantService.create("Other " + UUID.randomUUID());
            var local = accountFixtures.activate(
                    ProfileMother.completeExample("local-employee", tenant.id()), UUID.randomUUID());
            var foreign = accountFixtures.activate(
                    ProfileMother.completeExample("foreign-employee", other.id()), UUID.randomUUID());
            accountFixtures.activate(ProfileMother.completeExample(
                    "protected-local-admin", tenant.id(), Role.SYSTEM_ADMINISTRATOR), UUID.randomUUID());
            var transferOut = ProfileMother.completeExample(local.profile().username(), other.id());
            var transferIn = ProfileMother.completeExample(foreign.profile().username(), tenant.id());
            var foreignCreate = ProfileMother.completeExample("new-foreign-employee", other.id());
            var assignedRoles = ProfileMother.completeExample(local.profile().username(), tenant.id(),
                    Role.TENANT_LEAVE_MANAGER);
            // STUB
            // WHEN
            var visibleTenants = request(token, "GET", TENANTS, null);
            var visibleAccounts = request(token, "GET", ACCOUNTS, null);
            var ownSettings = request(token, "PUT", TENANTS + "/" + tenant.id(), new Name("Renamed local"));
            var ownAccount = request(token, "PUT", ACCOUNTS + "/" + local.id(), assignedRoles);
            var otherSettings = TENANTS + "/" + other.id();
            var otherAccount = ACCOUNTS + "/" + foreign.id();
            var denied = List.of(
                    request(token, "GET", otherSettings, null),
                    request(token, "PUT", otherSettings, new Name("Renamed foreign")),
                    request(token, "GET", otherAccount, null),
                    request(token, "POST", ACCOUNTS, new Create(foreignCreate, INITIAL_PASSWORD)),
                    request(token, "PUT", otherAccount, transferIn),
                    request(token, "PUT", ACCOUNTS + "/" + local.id(), transferOut),
                    request(token, "DELETE", otherAccount, null));
            // THEN
            assertThat(visibleTenants.statusCode()).isEqualTo(200);
            assertThat(objectMapper.readValue(visibleTenants.body(), Tenant[].class)).containsExactly(tenant);
            assertThat(visibleAccounts.statusCode()).isEqualTo(200);
            assertThat(objectMapper.readValue(visibleAccounts.body(), AccountResponse[].class))
                    .extracting(AccountResponse::id).containsExactlyInAnyOrder(administrator.id(), local.id());
            assertThat(ownSettings.statusCode()).isEqualTo(200);
            assertThat(ownAccount.statusCode()).isEqualTo(200);
            assertThat(denied).allSatisfy(response -> assertThat(response.statusCode())
                    .as("%s %s", response.request().method(), response.uri().getPath())
                    .isEqualTo(403));
            assertThat(tenantService.get(other.id())).isEqualTo(other);
            assertThat(accountService.get(local.id()).profile()).isEqualTo(assignedRoles);
            assertThat(accountService.get(foreign.id())).isEqualTo(foreign);
            assertThat(accountRepository.byUsername(foreignCreate.username())).isEmpty();
        }

        @Test
        void cannotGrantOrRemoveSystemAccessOrManageTenantLifecycle() throws Exception {
            // GIVEN
            var privileged = accountFixtures.activate(ProfileMother.completeExample(
                    "protected-administrator", tenant.id(), Role.SYSTEM_ADMINISTRATOR), UUID.randomUUID());
            var promotion = ProfileMother.completeExample(
                    administrator.profile().username(), tenant.id(), Role.SYSTEM_ADMINISTRATOR);
            var newAdmin = ProfileMother.completeExample("new-system-admin", tenant.id(), Role.SYSTEM_ADMINISTRATOR);
            var demotion = ProfileMother.completeExample(privileged.profile().username(), tenant.id());
            String protectedAccount = ACCOUNTS + "/" + privileged.id();
            // STUB
            // WHEN
            var denied = List.of(
                    request(token, "PUT", ACCOUNTS + "/" + administrator.id(), promotion),
                    request(token, "POST", ACCOUNTS, new Create(newAdmin, INITIAL_PASSWORD)),
                    request(token, "PUT", protectedAccount, demotion),
                    request(token, "DELETE", protectedAccount, null),
                    request(token, "POST", TENANTS, new Name("Unauthorized tenant")),
                    request(token, "DELETE", TENANTS + "/" + tenant.id(), null));
            // THEN
            assertThat(denied).allSatisfy(response -> assertThat(response.statusCode())
                    .as("%s %s", response.request().method(), response.uri().getPath())
                    .isEqualTo(403));
            assertThat(accountService.get(administrator.id())).isEqualTo(administrator);
            assertThat(accountService.get(privileged.id())).isEqualTo(privileged);
            assertThat(accountRepository.byUsername(newAdmin.username())).isEmpty();
        }

        @Test
        void addingTheApplicantRoleCombinesLeavePrivilegesWithoutGrantingAccountManagement() throws Exception {
            // GIVEN
            UUID subject = UUID.randomUUID();
            var employee = accountFixtures.activate(ProfileMother.completeExample(
                    "leave-employee", tenant.id(), Role.TENANT_LEAVE_SELF_MANAGER), subject);
            var combined = ProfileMother.completeExample(employee.profile().username(), tenant.id(),
                    Role.TENANT_LEAVE_SELF_MANAGER, Role.TENANT_LEAVE_APPLICANT);
            String path = ACCOUNTS + "/" + employee.id();
            // STUB
            String employeeToken = signedToken(subject, ADMIN_UI);
            // WHEN
            var before = request(token, "GET", path, null);
            var update = request(token, "PUT", path, combined);
            var after = request(token, "GET", path, null);
            var management = request(employeeToken, "GET", ACCOUNTS, null);
            // THEN
            assertThat(before.statusCode()).isEqualTo(200);
            assertThat(objectMapper.readValue(before.body(), AccountResponse.class).privileges())
                    .containsExactly(Privilege.DECIDE_OWN_LEAVE_REQUESTS);
            assertThat(update.statusCode()).isEqualTo(200);
            assertThat(after.statusCode()).isEqualTo(200);
            var saved = objectMapper.readValue(after.body(), AccountResponse.class);
            assertThat(saved.roles()).isEqualTo(combined.roles());
            assertThat(saved.privileges()).containsExactlyInAnyOrder(
                    Privilege.CREATE_VIEW_OWN_LEAVE_REQUESTS, Privilege.DECIDE_OWN_LEAVE_REQUESTS,
                    Privilege.VIEW_ACCEPTED_LEAVE_AND_SUMMARIES);
            assertThat(management.statusCode()).isEqualTo(403);
        }
    }

    private static void authenticate(UUID subject, String client) {
        Jwt jwt = Jwt.withTokenValue("test-access-token")
                .header("alg", "RS256")
                .subject(subject.toString())
                .claim("azp", client)
                .expiresAt(Instant.now().plusSeconds(120))
                .build();
        var context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(new JwtAuthenticationToken(jwt, List.of()));
        SecurityContextHolder.setContext(context);
    }

    private HttpResponse<String> request(String token, String method, String path, Object body)
            throws IOException, InterruptedException {
        var content = body == null
                ? HttpRequest.BodyPublishers.noBody()
                : HttpRequest.BodyPublishers.ofString(objectMapper.writeValueAsString(body));
        var request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .header("Authorization", "Bearer " + token)
                .header("Content-Type", "application/json")
                .method(method, content)
                .build();
        return HTTP.send(request, HttpResponse.BodyHandlers.ofString());
    }

    private String signedToken(UUID subject, String client) throws Exception {
        IDENTITY.stubFor(
                get(urlEqualTo("/realms/away-days/protocol/openid-connect/certs"))
                        .willReturn(
                                okJson(
                                        objectMapper.writeValueAsString(
                                                Map.of(
                                                        "keys",
                                                        List.of(
                                                                signingKey.toPublicJWK()
                                                                        .toJSONObject()))))));
        var jwt =
                new SignedJWT(
                        new JWSHeader.Builder(JWSAlgorithm.RS256).keyID(signingKey.getKeyID()).build(),
                        new JWTClaimsSet.Builder()
                                .subject(subject.toString())
                                .issuer(IDENTITY.baseUrl() + "/realms/away-days")
                                .audience("user-management")
                                .claim("azp", client)
                                .expirationTime(Date.from(Instant.now().plusSeconds(120)))
                                .build());
        jwt.sign(new RSASSASigner(signingKey));
        return jwt.serialize();
    }
}
