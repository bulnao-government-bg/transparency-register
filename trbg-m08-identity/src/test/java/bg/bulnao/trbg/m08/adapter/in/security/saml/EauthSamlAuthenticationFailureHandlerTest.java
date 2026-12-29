package bg.bulnao.trbg.m08.adapter.in.security.saml;

import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.ProviderManager;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.saml2.provider.service.authentication.Saml2AuthenticationToken;
import org.springframework.security.saml2.provider.service.registration.RelyingPartyRegistration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

class EauthSamlAuthenticationFailureHandlerTest {

    private static final String STATUS = "urn:oasis:names:tc:SAML:2.0:status:";

    @Test
    void refusal_carries_the_subcode_and_message_from_eauth() {
        assertThat(reason("Responder", "<p:StatusCode Value=\"" + STATUS + "AuthnFailed\"/>",
                "<p:StatusMessage>Отказ от\nпотребителя</p:StatusMessage>"))
                .isEqualTo(" | подкод: " + STATUS + "AuthnFailed | съобщение: Отказ от потребителя");
    }

    @Test
    void missing_subcode_and_message_are_stated() {
        assertThat(reason("Responder", "", "")).isEqualTo(" | подкод: няма | съобщение: няма");
    }

    @Test
    void personal_identifiers_and_long_texts_do_not_reach_the_log() {
        assertThat(reason("Responder", "", "<p:StatusMessage>ЕГН 0000000000 " + "я".repeat(5000) + "</p:StatusMessage>"))
                .contains("ЕГН ***").doesNotContain("0000000000").hasSizeLessThan(400);
    }

    @Test
    void success_and_unreadable_responses_add_nothing() {
        assertThat(reason("Success", "", "")).isEmpty();
        assertThat(reasonFor("<not-saml")).isEmpty();
    }

    private static String reason(String code, String subcode, String message) {
        return reasonFor("""
                <p:Response xmlns:p="urn:oasis:names:tc:SAML:2.0:protocol" ID="R1" Version="2.0"
                 IssueInstant="2026-12-29T08:51:49Z"><p:Status><p:StatusCode Value="%s">%s</p:StatusCode>%s</p:Status>
                </p:Response>""".formatted(STATUS + code, subcode, message));
    }

    /** През ProviderManager, както в SecurityConfig: той закача отговора към изключението. */
    private static String reasonFor(String response) {
        var registration = RelyingPartyRegistration.withRegistrationId("eauth").entityId("sp")
                .assertionConsumerServiceLocation("https://sp.example/acs")
                .assertingPartyMetadata(idp -> idp.entityId("idp").singleSignOnServiceLocation("https://idp.example/sso")
                        .wantAuthnRequestsSigned(false)).build();
        var exception = catchThrowableOfType(AuthenticationException.class,
                () -> new ProviderManager(new EauthAuthenticationProvider())
                        .authenticate(new Saml2AuthenticationToken(registration, response)));
        return EauthSamlAuthenticationFailureHandler.idpReason(exception);
    }
}
