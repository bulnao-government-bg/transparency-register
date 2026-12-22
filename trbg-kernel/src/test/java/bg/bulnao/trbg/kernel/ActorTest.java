package bg.bulnao.trbg.kernel;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ActorTest {

    @Test
    void institution_system_requires_authority_body_code() {
        assertThatThrownBy(() -> new Actor.InstitutionSystem(null))
                .isInstanceOf(NullPointerException.class);
    }

    @Test
    void institution_system_convenience_constructor_leaves_operator_reference_null() {
        Actor.InstitutionSystem actor = new Actor.InstitutionSystem("0500");

        assertThat(actor.authorityBodyCode()).isEqualTo("0500");
        assertThat(actor.operatorReference()).isNull();
    }

    @Test
    void role_parse_falls_back_to_unknown_for_removed_role_names() {
        assertThat(Actor.Role.parse("ART5_BODY_AUTHORIZED_PERSON")).isEqualTo(Actor.Role.UNKNOWN);
        assertThat(Actor.Role.parse("ADMINISTRATOR")).isEqualTo(Actor.Role.ADMINISTRATOR);
    }
}
