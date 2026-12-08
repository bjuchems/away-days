package org.awaydays.generaldataservice;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.matching;
import static com.github.tomakehurst.wiremock.client.WireMock.noContent;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.put;
import static com.github.tomakehurst.wiremock.client.WireMock.putRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.stubFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static com.github.tomakehurst.wiremock.client.WireMock.verify;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

import com.github.tomakehurst.wiremock.junit5.WireMockRuntimeInfo;
import com.github.tomakehurst.wiremock.junit5.WireMockTest;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

import java.nio.file.Path;

@WireMockTest
@ExtendWith(OutputCaptureExtension.class)
class SetupIntegrationTest {
    private static final String SYSTEM = "/internal/bootstrap/system";
    private static final String ADMINISTRATOR = "/internal/bootstrap/administrator";
    private static final String TOKEN = "/protocol/openid-connect/token";

    @Test
    void verifiesAnExistingAdministratorAndExits(
            WireMockRuntimeInfo server, @TempDir Path directory) throws Exception {
        // GIVEN
        String base = server.getHttpBaseUrl();
        // STUB
        stubFor(
                post("/realms/away-days" + TOKEN)
                        .willReturn(okJson("{\"access_token\":\"setup-token\"}")));
        stubFor(put(SYSTEM).willReturn(noContent()));
        stubFor(
                get(urlPathEqualTo(ADMINISTRATOR))
                        .withQueryParam("username", equalTo("Administrator"))
                        .willReturn(okJson("\"READY\"")));
        // WHEN
        GeneralDataServiceApplication.main(
                new String[] {
                    "administrator",
                    "--setup.keycloak-url=" + base,
                    "--setup.management-url=" + base,
                    "--setup.credential-directory=" + directory,
                    "--general_data_client_secret=test"
                });
        // THEN
        verify(
                putRequestedFor(urlEqualTo(SYSTEM))
                        .withHeader("Authorization", equalTo("Bearer setup-token"))
                        .withHeader(
                                "traceparent",
                                matching("00-[a-f0-9]{32}-[a-f0-9]{16}-[a-f0-9]{2}")));
        verify(0, putRequestedFor(urlEqualTo(ADMINISTRATOR)));
        assertThat(directory).isEmptyDirectory();
    }

    @Test
    void clientFailureStopsTheJobBeforeAdministratorSetup(
            WireMockRuntimeInfo server, CapturedOutput output) {
        // GIVEN
        String base = server.getHttpBaseUrl();
        String privateError = "upstream-private-detail";
        // STUB
        stubFor(
                post("/realms/master" + TOKEN)
                        .willReturn(okJson("{\"access_token\":\"master-token\"}")));
        stubFor(
                post("/admin/realms")
                        .willReturn(aResponse().withStatus(503).withBody(privateError)));
        // WHEN
        var failure =
                catchThrowable(
                        () ->
                                GeneralDataServiceApplication.main(
                                        new String[] {
                                            "--setup.keycloak-url=" + base,
                                            "--setup.management-url=" + base,
                                            "--setup_client_secret=test"
                                        }));
        // THEN
        assertThat(failure).hasRootCauseMessage("Setup step clients failed with HTTP 503");
        verify(0, putRequestedFor(urlEqualTo(SYSTEM)));
        verify(0, postRequestedFor(urlEqualTo("/realms/away-days" + TOKEN)));
        assertThat(output.getAll()).doesNotContain(privateError);
    }
}
