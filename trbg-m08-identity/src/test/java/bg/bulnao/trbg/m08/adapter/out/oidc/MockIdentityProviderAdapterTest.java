package bg.bulnao.trbg.m08.adapter.out.oidc;

import bg.bulnao.trbg.kernel.DomainException;
import bg.bulnao.trbg.m08.domain.AssuranceLevel;
import bg.bulnao.trbg.m08.domain.AuthenticatedIdentity;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class MockIdentityProviderAdapterTest {

    private final MockIdentityProviderAdapter adapter = new MockIdentityProviderAdapter();

    @Test
    void authenticate_treats_token_as_personIdentifier_with_high_assurance() {
        AuthenticatedIdentity identity = adapter.authenticate("9005171234");

        assertThat(identity.personIdentifier()).isEqualTo("9005171234");
        assertThat(identity.assuranceLevel()).isEqualTo(AssuranceLevel.HIGH);
    }

    @Test
    void authenticate_rejects_blank_token() {
        assertThatThrownBy(() -> adapter.authenticate(" ")).isInstanceOf(DomainException.class);
        assertThatThrownBy(() -> adapter.authenticate(null)).isInstanceOf(DomainException.class);
    }
}
