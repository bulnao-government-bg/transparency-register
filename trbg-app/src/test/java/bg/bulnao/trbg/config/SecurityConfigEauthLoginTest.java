package bg.bulnao.trbg.config;

import bg.bulnao.trbg.m08.adapter.in.security.saml.EauthAuthenticationProvider;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.security.authentication.ProviderManager;
import org.springframework.security.saml2.provider.service.registration.RelyingPartyRegistrationRepository;
import org.springframework.security.saml2.provider.service.web.authentication.Saml2AuthenticationRequestResolver;
import org.springframework.security.saml2.provider.service.web.authentication.Saml2WebSsoAuthenticationFilter;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.junit.jupiter.web.SpringJUnitWebConfig;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** ACS-ът трябва да минава през {@link EauthAuthenticationProvider}: вграденият на Spring отказва отговора на прод еАвт. */
@SpringJUnitWebConfig(SecurityConfigEauthLoginTest.Beans.class)
@TestPropertySource(properties = "trbg.eauth.mode=saml")
class SecurityConfigEauthLoginTest {

    @Configuration
    @Import(SecurityConfigDeclarationDocumentsTest.Beans.class)
    static class Beans {
        @Bean RelyingPartyRegistrationRepository registrations() {
            return Mockito.mock(RelyingPartyRegistrationRepository.class);
        }
        @Bean Saml2AuthenticationRequestResolver requestResolver() {
            return Mockito.mock(Saml2AuthenticationRequestResolver.class);
        }
    }

    @Autowired List<SecurityFilterChain> chains;

    @Test
    void acs_uses_only_the_eauth_provider() {
        var filter = chains.stream().flatMap(chain -> chain.getFilters().stream())
                .filter(Saml2WebSsoAuthenticationFilter.class::isInstance).findFirst().orElseThrow();
        var manager = (ProviderManager) ReflectionTestUtils.getField(filter, "authenticationManager");
        assertThat(manager.getProviders()).singleElement().isInstanceOf(EauthAuthenticationProvider.class);
        assertThat(manager).extracting("parent").isNull();
    }
}
