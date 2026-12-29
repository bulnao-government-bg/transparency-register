package bg.bulnao.trbg.m08.adapter.in.security.saml;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import static org.assertj.core.api.Assertions.assertThat;

class EauthPropertiesTest {

    @EnableConfigurationProperties(EauthProperties.class)
    static class Config {
    }

    private final ApplicationContextRunner runner = new ApplicationContextRunner().withUserConfiguration(Config.class);

    /** Празната стойност е това, което application.yml подава при липсваща TRBG_EAUTH_MODE. */
    @ParameterizedTest
    @ValueSource(strings = {"trbg.eauth.mode=", "trbg.eauth.environment=test"})
    void without_an_explicit_mode_the_application_does_not_start(String property) {
        runner.withPropertyValues(property).run(context -> assertThat(context).getFailure()
                .rootCause().hasMessageContaining("TRBG_EAUTH_MODE"));
    }

    @Test
    void the_mock_login_needs_to_be_requested_explicitly() {
        runner.withPropertyValues("trbg.eauth.mode=mock").run(context -> assertThat(
                context.getBean(EauthProperties.class).mode()).isEqualTo(EauthProperties.Mode.MOCK));
    }
}
