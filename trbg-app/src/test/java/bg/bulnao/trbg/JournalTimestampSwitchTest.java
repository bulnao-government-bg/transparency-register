package bg.bulnao.trbg;

import bg.bulnao.trbg.m12.adapter.out.timestamp.MockTimestampAuthorityAdapter;
import bg.bulnao.trbg.m12.adapter.out.timestamp.NoTimestampAdapter;
import bg.bulnao.trbg.m12.port.out.TimestampAuthorityPort;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import static org.assertj.core.api.Assertions.assertThat;

/** TRBG_JOURNAL_TIMESTAMP_ENABLED избира точно един източник на време за журнала. */
class JournalTimestampSwitchTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withUserConfiguration(MockTimestampAuthorityAdapter.class, NoTimestampAdapter.class);

    @Test
    void the_journal_is_without_a_timestamp_unless_it_is_switched_on() {
        assertIssuer(runner, "none");
        assertIssuer(runner.withPropertyValues("trbg.journal.timestamp-enabled=false"), "none");
        assertIssuer(runner.withPropertyValues("trbg.journal.timestamp-enabled=true"), "trbg-dev-mock-tsa");
    }

    private static void assertIssuer(ApplicationContextRunner runner, String issuer) {
        runner.run(context -> assertThat(context.getBean(TimestampAuthorityPort.class).issueTimestamp().issuer())
                .isEqualTo(issuer));
    }
}
