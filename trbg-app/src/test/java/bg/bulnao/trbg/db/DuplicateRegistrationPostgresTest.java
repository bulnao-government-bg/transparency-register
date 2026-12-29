package bg.bulnao.trbg.db;

import bg.bulnao.trbg.kernel.Actor;
import bg.bulnao.trbg.kernel.DomainException;
import bg.bulnao.trbg.kernel.RegistryIdentifier;
import bg.bulnao.trbg.m01.domain.*;
import bg.bulnao.trbg.m01.port.out.RegistryRecordRepository;
import bg.bulnao.trbg.m05.port.in.RegisterDraftAct;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Дубликатите се виждат от базата и стават разбираем отказ, а не 500 (виж {@link FlywayMigrationsTest}). */
@EnabledIfSystemProperty(named = "trbg.test.pg-url", matches = ".*//(localhost|127\\.0\\.0\\.1).*")
@SpringBootTest(properties = {"trbg.jwt.secret=duplicate-registration-test-only-secret-0123456789", "trbg.eauth.mode=mock"})
class DuplicateRegistrationPostgresTest {

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> System.getProperty("trbg.test.pg-url"));
        registry.add("spring.datasource.username", () -> System.getProperty("trbg.test.pg-user", "postgres"));
        registry.add("spring.datasource.password", () -> System.getProperty("trbg.test.pg-password", "test"));
    }

    @Autowired RegisterDraftAct drafts;
    @Autowired RegistryRecordRepository records;
    @Autowired PlatformTransactionManager transactionManager;

    @Test
    void a_second_draft_act_with_the_same_identifier_is_refused_with_a_message() {
        register("54-354-01-77");

        assertThatThrownBy(() -> register("54-354-01-77"))
                .isInstanceOf(DomainException.class).hasMessageContaining("Вече има регистриран проект на акт");
    }

    /** Друго нарушение (твърде дълъг номер) не се представя за дубликат. */
    @Test
    void another_database_violation_is_not_reported_as_a_duplicate() {
        assertThatThrownBy(() -> register("x".repeat(200))).isInstanceOf(DataIntegrityViolationException.class);
    }

    /** Конкурентно подаване, минало покрай предварителната проверка: пази индексът. */
    @Test
    void a_second_active_record_for_the_same_person_is_refused_with_a_message() {
        save();

        assertThatThrownBy(this::save)
                .isInstanceOf(DomainException.class).hasMessageContaining("Вече има активна безвъзмездна партида");
    }

    private void register(String identifier) {
        drafts.register("SIGNNA", Optional.of(identifier), Optional.empty(), "https://example.bg/77", "X",
                Actor.AutomatedSystem.TRBG);
    }

    private void save() {
        RegistryRecord record = RegistryRecord.restore(RegistryIdentifier.generate(), EntryType.NATURAL_PERSON,
                new NaturalPersonParticulars(new Person("EGN", "8503229879", "Мария", Optional.empty(), "Иванова"),
                        "maria@example.bg", "+359888000000", Optional.empty()),
                null, List.of("09"), List.of("1400"),
                List.of(new DraftActReference("OTHER", Optional.empty(), Optional.empty(), "н/п")),
                RegistrationStatus.SUBMITTED, null, null, null, null);
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> records.save(record));
    }
}
