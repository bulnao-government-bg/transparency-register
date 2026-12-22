package bg.bulnao.trbg.backoffice;

import bg.bulnao.trbg.kernel.Actor;
import bg.bulnao.trbg.kernel.DomainException;
import bg.bulnao.trbg.m08.adapter.in.security.JwtService;
import bg.bulnao.trbg.m08.adapter.in.web.LoginResponse;
import bg.bulnao.trbg.m08.adapter.out.signature.QtspCertificates;
import bg.bulnao.trbg.m08.application.UserAccountService;
import bg.bulnao.trbg.m08.domain.UserAccount;
import bg.bulnao.trbg.m10.port.out.EmailSenderPort;
import bg.bulnao.trbg.partner.InternalGatewayFilter;
import jakarta.servlet.http.HttpServletRequest;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.web.filter.ForwardedHeaderFilter;
import org.springframework.web.server.ResponseStatusException;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.cert.CertPath;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;
import java.util.Base64;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;

/** Двата служебни входа без парола: кой изобщо може да стигне до тях. */
class BackOfficeAuthPlaneTest {

    private final UserAccountService users = Mockito.mock(UserAccountService.class);
    private final JwtService jwt = Mockito.mock(JwtService.class);
    private final QtspCertificates qtsp = Mockito.mock(QtspCertificates.class);

    @Test
    void cert_login_is_disabled_without_a_gateway_secret() {
        CertAuthController controller = new CertAuthController(users, jwt, qtsp, "  ");

        assertThatThrownBy(() -> controller.cert("serialNumber=PNOBG-9005171234", "SUCCESS", null))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        e -> assertThat(e.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND));
        Mockito.verifyNoInteractions(users, jwt);
    }

    @Test
    void cert_login_checks_revocation_only_when_enabled() throws Exception {
        givenActiveAdministrator();
        assertThat(certLogin(null).token()).isEqualTo("token"); // изключена — не иска и хедъра

        given(qtsp.revocationCheckEnabled()).willReturn(true);
        given(qtsp.pathToTrustedProvider(any(), any())).willReturn(Mockito.mock(CertPath.class));
        assertThat(certLogin(escapedPem()).token()).isEqualTo("token");
        Mockito.verify(qtsp).pathToTrustedProvider(eq(anyRealCertificate()), eq(List.of()));

        given(qtsp.isRevoked(any())).willReturn(true);
        assertThatThrownBy(() -> certLogin(escapedPem())).isInstanceOf(DomainException.class).hasMessageContaining("отменен");
    }

    @Test
    void cert_login_fails_closed_when_the_certificate_cannot_be_checked() throws Exception {
        givenActiveAdministrator();
        given(qtsp.revocationCheckEnabled()).willReturn(true);

        // Стар образ на шлюза, който не подава сертификата; развален хедър; издател извън списъка.
        for (String header : new String[]{null, "", "%ZZ", "garbage", escapedPem()}) {
            assertThatThrownBy(() -> certLogin(header)).as("%s", header).isInstanceOf(DomainException.class);
        }
        Mockito.verifyNoInteractions(jwt);
    }

    private void givenActiveAdministrator() {
        UserAccount account = Mockito.mock(UserAccount.class);
        given(account.role()).willReturn(Actor.Role.ADMINISTRATOR);
        given(account.active()).willReturn(true);
        given(users.findByPersonIdentifier("9005171234")).willReturn(Optional.of(account));
        given(jwt.issueBackOffice(any(), any(), any())).willReturn("token");
    }

    private LoginResponse certLogin(String escapedPem) {
        return new CertAuthController(users, jwt, qtsp, "secret")
                .cert("serialNumber=PNOBG-9005171234", "SUCCESS", escapedPem);
    }

    private static X509Certificate anyRealCertificate() throws Exception {
        try (var in = new ClassPathResource("qtsp/trusted-qtsp-bundle.pem").getInputStream()) {
            return (X509Certificate) CertificateFactory.getInstance("X.509").generateCertificates(in).iterator().next();
        }
    }

    /** Като {@code $ssl_client_escaped_cert} на nginx. */
    private static String escapedPem() throws Exception {
        String pem = "-----BEGIN CERTIFICATE-----\n" + Base64.getMimeEncoder(64, new byte[]{'\n'})
                .encodeToString(anyRealCertificate().getEncoded()) + "\n-----END CERTIFICATE-----\n";
        return URLEncoder.encode(pem, StandardCharsets.UTF_8).replace("+", "%20");
    }

    @Test
    void break_glass_ignores_a_forged_forwarded_for_header() {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/v1/auth/break-glass");
        request.setRemoteAddr("10.1.2.3");
        request.addHeader("X-Forwarded-For", "127.0.0.1, 10.1.2.3");

        assertThatThrownBy(() -> breakGlassThroughFilters(request, "wrong"))
                .hasMessageContaining("само от самата машина");
    }

    @Test
    void break_glass_still_accepts_a_real_loopback_peer() {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/v1/auth/break-glass");
        request.setRemoteAddr("127.0.0.1");

        // Минава loopback проверката и стига до проверката на токена.
        assertThatThrownBy(() -> breakGlassThroughFilters(request, "wrong"))
                .hasMessageContaining("Невалиден авариен токен");
    }

    /** Редът на филтрите като в работещото приложение: ForwardedHeaderFilter минава пръв. */
    private void breakGlassThroughFilters(MockHttpServletRequest request, String token) throws Exception {
        BreakGlassController controller = new BreakGlassController(users, jwt, Mockito.mock(EmailSenderPort.class),
                "secret-token", "admin", "");
        InternalGatewayFilter gateway = new InternalGatewayFilter("");
        new ForwardedHeaderFilter().doFilter(request, new MockHttpServletResponse(),
                (forwarded, response) -> gateway.doFilter(forwarded, response,
                        (wrapped, ignored) -> controller.breakGlass((HttpServletRequest) wrapped,
                                new BreakGlassController.Request(token))));
    }
}
