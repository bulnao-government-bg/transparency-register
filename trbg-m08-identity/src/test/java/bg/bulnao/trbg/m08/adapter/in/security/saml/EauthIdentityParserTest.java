package bg.bulnao.trbg.m08.adapter.in.security.saml;

import bg.bulnao.trbg.kernel.DomainException;
import bg.bulnao.trbg.m08.domain.VerifiedIdentity;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class EauthIdentityParserTest {

    @Test
    void bulgarian_egn_is_stripped_to_the_bare_number_and_names_are_joined() {
        VerifiedIdentity identity = EauthIdentityParser.parse("PNOBG-9005171234", List.of("Иван Тодоров", "Георгиев"));

        assertThat(identity.personIdentifier()).isEqualTo("9005171234");
        assertThat(identity.eauthName()).isEqualTo("Иван Тодоров Георгиев");
    }

    @Test
    void missing_or_blank_name_attribute_gives_null_name() {
        assertThat(EauthIdentityParser.parse("PNOBG-9005171234", null).eauthName()).isNull();
        assertThat(EauthIdentityParser.parse("PNOBG-9005171234", List.of(" ")).eauthName()).isNull();
    }

    @Test
    void foreign_eidas_identifier_must_not_collapse_into_a_bulgarian_egn() {
        // PNODE-1010101010 преди се свеждаше до 1010101010 = валиден български ЕГН → вход в чужд акаунт
        assertThatThrownBy(() -> EauthIdentityParser.parse("PNODE-1010101010", null)).isInstanceOf(DomainException.class);
        assertThatThrownBy(() -> EauthIdentityParser.parse("IDCBG-1010101010", null)).isInstanceOf(DomainException.class);
    }

    @Test
    void malformed_identifiers_are_rejected() {
        assertThatThrownBy(() -> EauthIdentityParser.parse("1010101010", null)).isInstanceOf(DomainException.class);
        assertThatThrownBy(() -> EauthIdentityParser.parse("PNOBG-101010101", null)).isInstanceOf(DomainException.class);
        assertThatThrownBy(() -> EauthIdentityParser.parse("PNOBG-10101010101", null)).isInstanceOf(DomainException.class);
        assertThatThrownBy(() -> EauthIdentityParser.parse("PNOBG-10101010ab", null)).isInstanceOf(DomainException.class);
    }
}
