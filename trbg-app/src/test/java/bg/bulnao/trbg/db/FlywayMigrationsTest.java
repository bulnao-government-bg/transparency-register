package bg.bulnao.trbg.db;

import bg.bulnao.trbg.backoffice.FirstAdministrator;
import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.MigrationInfo;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Map;
import java.util.Properties;
import java.util.TreeMap;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * Защита при надграждане на Flyway/PostgreSQL (виж docs/flyway-upgrade-plan.md): всички миграции от
 * всички модули (classpath на trbg-app) минават от нула върху РЕАЛЕН Postgres, а техните checksum-ове
 * съвпадат с закотвените в {@code flyway-checksums.properties}. Закотвените checksum-ове са
 * изчислени от Flyway 10.22 — ако нова версия смята различно, вече приложена партида на продукция
 * ще счупи старта с "Migration checksum mismatch". Същият тест пази и срещу редакция на приложена
 * миграция (CLAUDE.md).
 *
 * <p>Пропуска се без {@code -Dtrbg.test.pg-url} (обичайният {@code mvn test} няма Postgres). Базата
 * се ЧИСТИ ({@code clean}) — приема се само localhost/127.0.0.1. Пуска се със
 * {@code scripts/flyway-upgrade-check.sh} (стартира postgres в Docker).
 * Нов запис в файла с checksum-ове: {@code -Dtrbg.flyway.dump=<файл>} го презаписва от текущото състояние.
 */
class FlywayMigrationsTest {

    private static final String URL = System.getProperty("trbg.test.pg-url");
    private static final String USER = System.getProperty("trbg.test.pg-user", "postgres");
    private static final String PASSWORD = System.getProperty("trbg.test.pg-password", "test");

    @BeforeAll
    static void requireLocalPostgres() {
        assumeTrue(URL != null, "няма -Dtrbg.test.pg-url — пропуска се (нужен е реален Postgres)");
        assertThat(URL).as("clean се прави само на локална база").containsAnyOf("//localhost", "//127.0.0.1");
    }

    private static Flyway flyway() {
        return Flyway.configure()
                .dataSource(URL, USER, PASSWORD)
                .locations("classpath:db/migration")
                .cleanDisabled(false)
                .load();
    }

    private static Map<String, String> pending(Flyway flyway) {
        Map<String, String> checksums = new TreeMap<>();
        for (MigrationInfo m : flyway.info().all()) {
            checksums.put(m.getVersion().getVersion(), String.valueOf(m.getChecksum()));
        }
        return checksums;
    }

    @Test
    void checksums_match_those_pinned_with_flyway_10_22() throws IOException {
        Flyway flyway = flyway();
        flyway.clean();
        Map<String, String> actual = pending(flyway);

        String dump = System.getProperty("trbg.flyway.dump");
        if (dump != null) {
            Properties out = new Properties();
            out.putAll(actual);
            try (OutputStream os = Files.newOutputStream(Path.of(dump))) {
                out.store(os, "Flyway checksum-ове на миграциите (виж FlywayMigrationsTest)");
            }
            return;
        }
        Properties pinned = new Properties();
        try (InputStream in = FlywayMigrationsTest.class.getResourceAsStream("/flyway-checksums.properties")) {
            assertThat(in).as("липсва flyway-checksums.properties").isNotNull();
            pinned.load(in);
        }
        assertThat(pinned).as("закотвени миграции").isNotEmpty();
        // само закотвените се сравняват — нова миграция (още непубликувана) не чупи теста
        for (String version : pinned.stringPropertyNames()) {
            assertThat(actual).as("миграция V" + version + " (променена, изтрита или checksum-ът се смята различно)")
                    .containsEntry(version, pinned.getProperty(version));
        }
    }

    /** Срокът в публичните указания трябва да е същият, по който М13 брои закъснелите срещи. */
    @Test
    void the_guidelines_page_states_the_three_day_term_for_recording_meetings() throws SQLException {
        Flyway flyway = flyway();
        flyway.clean();
        flyway.migrate();

        try (Connection c = DriverManager.getConnection(URL, USER, PASSWORD);
             ResultSet rs = c.createStatement().executeQuery(
                     "SELECT body_markdown FROM content_page WHERE slug = 'guidelines'")) {
            assertThat(rs.next()).isTrue();
            assertThat(rs.getString(1))
                    .contains("Срещите се вписват в 3-дневен срок от провеждането им (чл. 9, ал. 1 от Наредбата)")
                    .doesNotContain("14-дневен");
        }
    }

    /** Нова (и продукционна) база: никой не е активен, докато .env не даде първия администратор. */
    @Test
    void a_new_database_has_no_active_test_accounts() throws SQLException {
        Flyway flyway = flyway();
        flyway.clean();
        flyway.migrate();

        JdbcTemplate jdbc = new JdbcTemplate(new DriverManagerDataSource(URL, USER, PASSWORD));
        new FirstAdministrator(jdbc, "", "").apply();
        assertThat(activeAccounts(jdbc)).isNull();
        assertThatThrownBy(() -> new FirstAdministrator(jdbc, "7501010011", "Проба Проба").apply())
                .isInstanceOf(IllegalStateException.class);

        new FirstAdministrator(jdbc, "7501010010", "Проба Проба").apply();
        assertThat(activeAccounts(jdbc)).isEqualTo("admin 7501010010 Проба Проба");

        // Веднъж зададен, акаунтът не се променя и не се активира повторно от .env.
        jdbc.update("UPDATE user_account SET active = FALSE");
        new FirstAdministrator(jdbc, "7501011232", "Друг").apply();
        assertThat(activeAccounts(jdbc)).isNull();
    }

    private static String activeAccounts(JdbcTemplate jdbc) {
        return jdbc.queryForObject("SELECT string_agg(username || ' ' || person_identifier || ' ' || full_name, ',') "
                + "FROM user_account WHERE active", String.class);
    }

    @Test
    void all_migrations_apply_from_scratch_and_validate() {
        Flyway flyway = flyway();
        flyway.clean();

        int applied = flyway.migrate().migrationsExecuted;

        assertThat(applied).isGreaterThanOrEqualTo(45);
        assertThat(flyway.info().pending()).isEmpty();
        flyway.validate();
        // повторно пускане не прави нищо (идемпотентност при рестарт на trbg-app)
        assertThat(flyway.migrate().migrationsExecuted).isZero();
    }
}
