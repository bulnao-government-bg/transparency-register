package bg.bulnao.trbg.db;

import bg.bulnao.trbg.kernel.Actor;
import bg.bulnao.trbg.kernel.DomainException;
import bg.bulnao.trbg.kernel.RegistryIdentifier;
import bg.bulnao.trbg.m01.application.RegistryRecordService;
import bg.bulnao.trbg.m01.domain.*;
import bg.bulnao.trbg.m01.port.out.RegistryRecordRepository;
import bg.bulnao.trbg.m02.domain.DeclarantCapacity;
import bg.bulnao.trbg.m02.domain.DeregistrationRequest;
import bg.bulnao.trbg.m02.port.in.ManageDeregistrationRequest;
import bg.bulnao.trbg.m02.port.in.ReviewDeregistrationRequests;
import bg.bulnao.trbg.m02.port.out.DeregistrationRequestRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Одобряване на заявление за заличаване, докато оттеглянето му още не е комитнато (виж {@link FlywayMigrationsTest}). */
@EnabledIfSystemProperty(named = "trbg.test.pg-url", matches = ".*//(localhost|127\\.0\\.0\\.1).*")
@SpringBootTest(properties = {"trbg.jwt.secret=deregistration-race-test-only-secret-0123456789", "trbg.eauth.mode=mock"})
class DeregistrationRacePostgresTest {

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> System.getProperty("trbg.test.pg-url"));
        registry.add("spring.datasource.username", () -> System.getProperty("trbg.test.pg-user", "postgres"));
        registry.add("spring.datasource.password", () -> System.getProperty("trbg.test.pg-password", "test"));
    }

    @Autowired RegistryRecordService registry;
    @Autowired ManageDeregistrationRequest declarant;
    @Autowired ReviewDeregistrationRequests official;
    @Autowired RegistryRecordRepository records;
    @Autowired DeregistrationRequestRepository requests;
    @Autowired PlatformTransactionManager transactionManager;

    @Test
    void approval_waits_for_a_withdrawal_in_progress_and_then_refuses() throws Exception {
        String egn = "9005171234";
        RegistryRecord record = RegistryRecord.restore(RegistryIdentifier.generate(), EntryType.NATURAL_PERSON,
                new NaturalPersonParticulars(new Person("EGN", egn, "Иван", Optional.empty(), "Иванов"),
                        "ivan@example.bg", "+359888000000", Optional.empty()),
                null, List.of("09"), List.of("1400"),
                List.of(new DraftActReference("OTHER", Optional.empty(), Optional.empty(), "н/п")),
                RegistrationStatus.REGISTERED, RegistrationNumber.generate(2026, "0500", 3, 977), null, null, null);
        records.save(record);
        Instant now = Instant.now().truncatedTo(ChronoUnit.MICROS);
        DeregistrationRequest request = DeregistrationRequest.restore(RegistryIdentifier.generate(), record.id(), now,
                DeregistrationRequest.Status.UNDER_REVIEW, now, DeclarantCapacity.AUTHORIZED_PERSON, "преглед", null, null);
        requests.save(request);

        CountDownLatch withdrawn = new CountDownLatch(1);
        CompletableFuture<Void> withdrawal = CompletableFuture.runAsync(() ->
                new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
                    declarant.withdraw(record.id(), UUID.randomUUID(), egn, Actor.AutomatedSystem.TRBG);
                    withdrawn.countDown();
                    pause(); // още без commit
                }));
        assertThat(withdrawn.await(10, TimeUnit.SECONDS)).isTrue();

        assertThatThrownBy(() -> official.approve(request.id(), Actor.AutomatedSystem.TRBG))
                .isInstanceOf(DomainException.class);
        withdrawal.get(10, TimeUnit.SECONDS);

        assertThat(requests.findById(request.id()).orElseThrow().status())
                .isEqualTo(DeregistrationRequest.Status.WITHDRAWN);
        assertThat(records.findById(record.id()).orElseThrow().status()).isEqualTo(RegistrationStatus.REGISTERED);
    }

    /** save() записва всички колони: действие, прочело партидата преди заличаването, не бива да го отмени. */
    @Test
    void adding_a_draft_act_during_a_deregistration_does_not_bring_the_record_back() throws Exception {
        List<DraftActReference> acts = List.of(new DraftActReference("OTHER", Optional.empty(), Optional.empty(), "н/п"));
        RegistryRecord record = RegistryRecord.restore(RegistryIdentifier.generate(), EntryType.NATURAL_PERSON,
                new NaturalPersonParticulars(new Person("EGN", "8503229879", "Иван", Optional.empty(), "Иванов"),
                        "", "+359888000000", Optional.empty()),
                null, List.of("09"), List.of("1400"), acts,
                RegistrationStatus.REGISTERED, RegistrationNumber.generate(2026, "0500", 3, 978), null, null, null);
        records.save(record);

        CountDownLatch deregistered = new CountDownLatch(1);
        CompletableFuture<Void> deregistration = CompletableFuture.runAsync(() ->
                new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
                    registry.deregisterOfficially(record.id(), "проба", Actor.AutomatedSystem.TRBG);
                    deregistered.countDown();
                    pause(); // още без commit
                }));
        assertThat(deregistered.await(10, TimeUnit.SECONDS)).isTrue();

        assertThatThrownBy(() -> registry.addDraftActs(record.id(), acts, Actor.AutomatedSystem.TRBG))
                .isInstanceOf(DomainException.class);
        deregistration.get(10, TimeUnit.SECONDS);
        assertThat(records.findById(record.id()).orElseThrow().status()).isEqualTo(RegistrationStatus.DEREGISTERED);
    }

    private static void pause() {
        try {
            Thread.sleep(1500);
        } catch (InterruptedException e) {
            throw new IllegalStateException(e);
        }
    }
}
