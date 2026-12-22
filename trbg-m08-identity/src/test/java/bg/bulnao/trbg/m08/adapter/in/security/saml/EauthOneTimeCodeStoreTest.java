package bg.bulnao.trbg.m08.adapter.in.security.saml;

import bg.bulnao.trbg.m08.adapter.in.web.LoginResponse;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class EauthOneTimeCodeStoreTest {

    private final EauthOneTimeCodeStore store = new EauthOneTimeCodeStore();
    private final LoginResponse response = new LoginResponse("jwt", "9005171234",
            "INTEREST_REPRESENTATIVE", null, "Иван Тестов");

    @Test
    void store_then_consume_with_the_same_state_returns_the_response_once() {
        String code = store.store(EauthExchangeResult.loggedIn(response), "nonce-A");

        assertThat(store.consume(code, "nonce-A")).contains(EauthExchangeResult.loggedIn(response));
        assertThat(store.consume(code, "nonce-A")).isEmpty();
    }

    @Test
    void code_planted_in_another_browser_is_refused_login_csrf() {
        String attackersCode = store.store(EauthExchangeResult.loggedIn(response), "nonce-of-the-attacker");

        // жертвата има друг (или никакъв) state в sessionStorage — нападателят не може да я "вкара" в акаунта си
        assertThat(store.consume(attackersCode, "nonce-of-the-victim")).isEmpty();
    }

    @Test
    void a_wrong_state_burns_the_code_so_the_state_cannot_be_guessed_by_retrying() {
        String code = store.store(EauthExchangeResult.loggedIn(response), "nonce-A");

        assertThat(store.consume(code, "guess-1")).isEmpty();
        assertThat(store.consume(code, "nonce-A")).isEmpty();
    }

    @Test
    void missing_state_on_either_side_is_refused() {
        assertThat(store.consume(store.store(EauthExchangeResult.loggedIn(response), null), null)).isEmpty();
        assertThat(store.consume(store.store(EauthExchangeResult.loggedIn(response), "nonce-A"), null)).isEmpty();
        assertThat(store.consume(store.store(EauthExchangeResult.loggedIn(response), null), "nonce-A")).isEmpty();
    }

    @Test
    void consume_returns_empty_for_unknown_code() {
        assertThat(store.consume("не-съществува", "nonce-A")).isEmpty();
    }
}
