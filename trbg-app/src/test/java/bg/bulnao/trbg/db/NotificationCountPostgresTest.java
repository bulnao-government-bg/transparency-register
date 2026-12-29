package bg.bulnao.trbg.db;

import bg.bulnao.trbg.kernel.Actor;
import bg.bulnao.trbg.kernel.RegistryIdentifier;
import bg.bulnao.trbg.m10.domain.Notification;
import bg.bulnao.trbg.m10.domain.NotificationChannel;
import bg.bulnao.trbg.m10.domain.NotificationStatus;
import bg.bulnao.trbg.m10.domain.NotificationTarget;
import bg.bulnao.trbg.m10.port.in.FindNotifications;
import bg.bulnao.trbg.m10.port.out.NotificationRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/** Броячът на непрочетени по партида срещу реален Postgres (виж {@link FlywayMigrationsTest}). */
@EnabledIfSystemProperty(named = "trbg.test.pg-url", matches = ".*//(localhost|127\\.0\\.0\\.1).*")
@SpringBootTest(properties = {"trbg.jwt.secret=notification-count-test-only-secret-0123456789", "trbg.eauth.mode=mock"})
class NotificationCountPostgresTest {

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> System.getProperty("trbg.test.pg-url"));
        registry.add("spring.datasource.username", () -> System.getProperty("trbg.test.pg-user", "postgres"));
        registry.add("spring.datasource.password", () -> System.getProperty("trbg.test.pg-password", "test"));
    }

    @Autowired NotificationRepository repository;
    @Autowired FindNotifications findNotifications;

    @Test
    void email_copies_are_not_counted_as_unread_messages() {
        RegistryIdentifier record = RegistryIdentifier.generate();
        long before = count(record);
        repository.save(notification(record, NotificationChannel.INTERNAL_INBOX));
        repository.save(notification(record, NotificationChannel.EMAIL));

        assertThat(count(record) - before).isEqualTo(1);
    }

    private long count(RegistryIdentifier record) {
        return findNotifications.countUnreadForInbox(UUID.randomUUID(), Actor.Role.INTEREST_REPRESENTATIVE,
                List.of(record));
    }

    private static Notification notification(RegistryIdentifier record, NotificationChannel channel) {
        return new Notification(RegistryIdentifier.generate(), Optional.of(new NotificationTarget.ForRegistryRecord(record)),
                channel, Optional.empty(), Optional.empty(), "Тема", "Текст", Instant.now(),
                NotificationStatus.SENT, Optional.empty());
    }
}
