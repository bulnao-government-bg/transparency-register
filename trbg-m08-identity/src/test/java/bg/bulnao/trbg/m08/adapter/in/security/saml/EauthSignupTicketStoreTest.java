package bg.bulnao.trbg.m08.adapter.in.security.saml;

import bg.bulnao.trbg.m08.domain.VerifiedIdentity;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class EauthSignupTicketStoreTest {

    private final EauthSignupTicketStore store = new EauthSignupTicketStore();
    private final VerifiedIdentity identity = new VerifiedIdentity("9005171234", "Иван Тестов");

    @Test
    void the_ticket_carries_the_server_side_verified_identity() {
        String id = store.issue(identity, "nonce-A");

        assertThat(store.find(id, "nonce-A")).get().extracting(t -> t.identity()).isEqualTo(identity);
    }

    @Test
    void find_does_not_burn_the_ticket_so_the_form_can_be_resubmitted_until_remove() {
        String id = store.issue(identity, "nonce-A");

        assertThat(store.find(id, "nonce-A")).isPresent();
        assertThat(store.find(id, "nonce-A")).isPresent();
        store.remove(id);
        assertThat(store.find(id, "nonce-A")).isEmpty();
    }

    @Test
    void ticket_is_unusable_from_another_browser_or_without_state() {
        String id = store.issue(identity, "nonce-A");

        assertThat(store.find(id, "nonce-OTHER")).isEmpty();
        assertThat(store.find(id, null)).isEmpty();
        assertThat(store.find(null, "nonce-A")).isEmpty();
        assertThat(store.find("не-съществува", "nonce-A")).isEmpty();
    }
}
