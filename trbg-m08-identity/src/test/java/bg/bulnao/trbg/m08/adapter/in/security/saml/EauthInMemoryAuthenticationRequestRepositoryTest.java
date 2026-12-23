package bg.bulnao.trbg.m08.adapter.in.security.saml;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.saml2.provider.service.authentication.AbstractSaml2AuthenticationRequest;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class EauthInMemoryAuthenticationRequestRepositoryTest {

    private final EauthInMemoryAuthenticationRequestRepository repository =
            new EauthInMemoryAuthenticationRequestRepository();

    private static MockHttpServletRequest acsPost(String inResponseTo) {
        String xml = "<?xml version=\"1.0\"?><saml2p:Response xmlns:saml2p=\"urn:oasis:names:tc:SAML:2.0:protocol\" "
                + "Destination=\"https://tr-test.bulnao.government.bg/login/saml2/sso/eauth\" ID=\"_x\" "
                + "InResponseTo=\"" + inResponseTo + "\" Version=\"2.0\"/>";
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/login/saml2/sso/eauth");
        request.setParameter("SAMLResponse",
                Base64.getEncoder().encodeToString(xml.getBytes(StandardCharsets.UTF_8)));
        return request;
    }

    private AbstractSaml2AuthenticationRequest saved(String id) {
        AbstractSaml2AuthenticationRequest authnRequest = mock(AbstractSaml2AuthenticationRequest.class);
        when(authnRequest.getId()).thenReturn(id);
        repository.saveAuthenticationRequest(authnRequest, new MockHttpServletRequest(), new MockHttpServletResponse());
        return authnRequest;
    }

    @Test
    void loads_the_saved_request_by_InResponseTo_without_any_session() {
        AbstractSaml2AuthenticationRequest authnRequest = saved("ARQ1");

        assertThat(repository.loadAuthenticationRequest(acsPost("ARQ1"))).isSameAs(authnRequest);
    }

    @Test
    void state_given_at_login_start_is_handed_to_the_acs_request() {
        MockHttpServletRequest start = new MockHttpServletRequest("GET", "/saml2/authenticate/eauth");
        start.setParameter("state", "nonce-A");
        AbstractSaml2AuthenticationRequest authnRequest = mock(AbstractSaml2AuthenticationRequest.class);
        when(authnRequest.getId()).thenReturn("ARQ1");
        repository.saveAuthenticationRequest(authnRequest, start, new MockHttpServletResponse());

        MockHttpServletRequest acs = acsPost("ARQ1");
        repository.loadAuthenticationRequest(acs);

        assertThat(acs.getAttribute(EauthInMemoryAuthenticationRequestRepository.STATE_ATTRIBUTE)).isEqualTo("nonce-A");
    }

    @Test
    void login_started_without_state_yields_no_state_attribute() {
        saved("ARQ1");
        MockHttpServletRequest acs = acsPost("ARQ1");

        repository.loadAuthenticationRequest(acs);

        assertThat(acs.getAttribute(EauthInMemoryAuthenticationRequestRepository.STATE_ATTRIBUTE)).isNull();
    }

    @Test
    void remove_is_single_use() {
        AbstractSaml2AuthenticationRequest authnRequest = saved("ARQ1");

        assertThat(repository.removeAuthenticationRequest(acsPost("ARQ1"), new MockHttpServletResponse()))
                .isSameAs(authnRequest);
        assertThat(repository.loadAuthenticationRequest(acsPost("ARQ1"))).isNull();
    }

    @Test
    void unknown_InResponseTo_or_garbage_SAMLResponse_finds_nothing() {
        saved("ARQ1");
        MockHttpServletRequest garbage = new MockHttpServletRequest("POST", "/login/saml2/sso/eauth");
        garbage.setParameter("SAMLResponse", "%%%не-е-base64%%%");

        assertThat(repository.loadAuthenticationRequest(acsPost("ARQ-OTHER"))).isNull();
        assertThat(repository.loadAuthenticationRequest(garbage)).isNull();
        assertThat(repository.loadAuthenticationRequest(new MockHttpServletRequest())).isNull();
    }

    /** ACS е анонимен: отговор, пълен с „почти“ елементи, не бива да отнема време, растящо квадратично с размера. */
    @Test
    void a_large_malicious_response_is_refused_quickly() {
        String xml = "<a>" + "<Response ".repeat(100_000);
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/login/saml2/sso/eauth");
        request.setParameter("SAMLResponse", Base64.getEncoder().encodeToString(xml.getBytes(StandardCharsets.UTF_8)));

        assertTimeoutPreemptively(Duration.ofSeconds(2),
                () -> assertThat(repository.loadAuthenticationRequest(request)).isNull());
    }

    @Test
    void only_the_root_element_is_read_and_a_dtd_is_refused() {
        saved("ARQ1");
        for (String xml : new String[]{"<x><Response InResponseTo=\"ARQ1\"/></x>",
                "<!DOCTYPE Response [<!ENTITY e \"ARQ1\">]><Response InResponseTo=\"ARQ1\"/>"}) {
            MockHttpServletRequest request = new MockHttpServletRequest("POST", "/login/saml2/sso/eauth");
            request.setParameter("SAMLResponse", Base64.getEncoder().encodeToString(xml.getBytes(StandardCharsets.UTF_8)));
            assertThat(repository.loadAuthenticationRequest(request)).isNull();
        }
    }
}
