package bg.bulnao.trbg.m01.application;

import bg.bulnao.trbg.kernel.Actor;
import bg.bulnao.trbg.kernel.DomainException;
import bg.bulnao.trbg.kernel.RegistryIdentifier;
import bg.bulnao.trbg.m01.domain.*;
import bg.bulnao.trbg.m01.port.out.RegistrationNumberGenerator;
import bg.bulnao.trbg.m01.port.out.RegistryRecordRepository;
import bg.bulnao.trbg.m10.domain.NotificationChannel;
import bg.bulnao.trbg.m10.domain.NotificationTarget;
import bg.bulnao.trbg.m10.port.in.SendNotification;
import bg.bulnao.trbg.m12.port.in.AppendJournalEntry;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/** Покрива само новото: най-много 1 активна безвъзмездна и 1 активна възмездна (на
 * възложител) партида за едно ФЛ/ЮЛ — виж {@code IdentityKey}/V23 миграцията. Останалите
 * команди на {@link RegistryRecordService} са тънки делегации без разклонена логика. */
class RegistryRecordServiceTest {

    private static final List<String> POLICY_AREAS = List.of("09");
    private static final List<String> AREA_OF_INTEREST = List.of("1400");
    private static final List<DraftActReference> DRAFT_ACTS =
            List.of(new DraftActReference("OTHER", Optional.empty(), Optional.empty(), "н/п"));
    private static final Actor ACTOR = Actor.AutomatedSystem.TRBG;

    private final RegistryRecordRepository repository = mock(RegistryRecordRepository.class);
    private final RegistrationNumberGenerator numberGenerator = mock(RegistrationNumberGenerator.class);
    private final AppendJournalEntry journal = mock(AppendJournalEntry.class);
    private final SendNotification sendNotification = mock(SendNotification.class);
    private final RegistryRecordService service =
            new RegistryRecordService(repository, numberGenerator, journal, sendNotification, "https://registar.example.bg");

    private static NaturalPersonParticulars naturalParticulars() {
        Person person = new Person("EGN", "1234567890", "Иван", Optional.empty(), "Иванов");
        return new NaturalPersonParticulars(person, "ivan@example.bg", "+359888000000", Optional.empty());
    }

    @Test
    void submit_rejects_second_active_free_registration_for_same_person() {
        when(repository.existsActiveDuplicate(new IdentityKey("EGN", "1234567890"), Optional.empty()))
                .thenReturn(true);

        assertThatThrownBy(() -> service.submit(EntryType.NATURAL_PERSON, naturalParticulars(), Optional.empty(),
                POLICY_AREAS, AREA_OF_INTEREST, DRAFT_ACTS, null, ACTOR))
                .isInstanceOf(DomainException.class)
                .hasMessageContaining("безвъзмездна");

        verify(repository, never()).save(any());
    }

    @Test
    void submit_rejects_second_active_paid_registration_for_same_principal() {
        Person principalPerson = new Person("EGN", "9876543210", "Петър", Optional.empty(), "Петров");
        Principal principal = new NaturalPersonPrincipal(principalPerson);
        when(repository.existsActiveDuplicate(new IdentityKey("EGN", "1234567890"),
                Optional.of(new IdentityKey("EGN", "9876543210")))).thenReturn(true);

        assertThatThrownBy(() -> service.submit(EntryType.NATURAL_PERSON, naturalParticulars(), Optional.of(principal),
                POLICY_AREAS, AREA_OF_INTEREST, DRAFT_ACTS, null, ACTOR))
                .isInstanceOf(DomainException.class)
                .hasMessageContaining("възложител");

        verify(repository, never()).save(any());
    }

    @Test
    void discardDraft_deletes_a_draft() {
        RegistryRecord draft = RegistryRecord.submit(EntryType.NATURAL_PERSON, naturalParticulars(), null,
                POLICY_AREAS, AREA_OF_INTEREST, DRAFT_ACTS, null, ACTOR).record();
        when(repository.findById(draft.id())).thenReturn(Optional.of(draft));

        service.discardDraft(draft.id(), ACTOR);

        verify(repository).deleteById(draft.id());
    }

    @Test
    void discardDraft_rejects_a_non_draft() {
        RegistryIdentifier id = RegistryIdentifier.generate();
        RegistryRecord registered = RegistryRecord.restore(id, EntryType.NATURAL_PERSON, naturalParticulars(),
                null, POLICY_AREAS, AREA_OF_INTEREST, DRAFT_ACTS, RegistrationStatus.REGISTERED,
                RegistrationNumber.of("2600000000000001"), null, null, null);
        when(repository.findById(id)).thenReturn(Optional.of(registered));

        assertThatThrownBy(() -> service.discardDraft(id, ACTOR))
                .isInstanceOf(DomainException.class)
                .hasMessageContaining("чернова");

        verify(repository, never()).deleteById(any());
    }

    @Test
    void approve_registers_only_a_record_awaiting_review() {
        when(numberGenerator.next()).thenReturn(RegistrationNumber.generate(2026, "0500", 1, 1));
        for (RegistrationStatus status : RegistrationStatus.values()) {
            RegistryIdentifier id = RegistryIdentifier.generate();
            when(repository.findById(id)).thenReturn(Optional.of(RegistryRecord.restore(id, EntryType.NATURAL_PERSON,
                    naturalParticulars(), null, POLICY_AREAS, AREA_OF_INTEREST, DRAFT_ACTS, status, null, null, null, null)));
            if (status == RegistrationStatus.UNDER_REVIEW) {
                service.approve(id, ACTOR);
            } else {
                assertThatThrownBy(() -> service.approve(id, ACTOR)).as(status.name()).isInstanceOf(DomainException.class);
            }
        }
        verify(repository, times(1)).save(any());
    }

    @Test
    void corrections_need_instructions() {
        RegistryIdentifier id = RegistryIdentifier.generate();
        when(repository.findById(id)).thenReturn(Optional.of(RegistryRecord.restore(id, EntryType.NATURAL_PERSON,
                naturalParticulars(), null, POLICY_AREAS, AREA_OF_INTEREST, DRAFT_ACTS, RegistrationStatus.UNDER_REVIEW,
                null, null, null, null)));
        assertThatThrownBy(() -> service.requestCorrections(id, " ", ACTOR)).isInstanceOf(DomainException.class);
        verify(repository, never()).save(any());
    }

    @Test
    void submit_allows_second_active_paid_registration_for_a_different_principal() {
        Person principalPerson = new Person("EGN", "9876543210", "Петър", Optional.empty(), "Петров");
        Principal principal = new NaturalPersonPrincipal(principalPerson);
        when(repository.existsActiveDuplicate(any(), any())).thenReturn(false);

        service.submit(EntryType.NATURAL_PERSON, naturalParticulars(), Optional.of(principal),
                POLICY_AREAS, AREA_OF_INTEREST, DRAFT_ACTS, null, ACTOR);

        verify(repository).save(any());
    }

    @Test
    void register_notifies_inbox_and_declared_email_with_links() {
        RegistryIdentifier id = RegistryIdentifier.generate();
        RegistryRecord record = RegistryRecord.restore(id, EntryType.NATURAL_PERSON, naturalParticulars(), null,
                POLICY_AREAS, AREA_OF_INTEREST, DRAFT_ACTS, RegistrationStatus.UNDER_REVIEW, null, null, null, null);
        RegistrationNumber number = RegistrationNumber.generate(2026, "0500", 1, 1);
        when(repository.findById(id)).thenReturn(Optional.of(record));
        when(numberGenerator.next()).thenReturn(number);

        service.register(id, ACTOR);

        Map<String, String> params = Map.of("name", "Иван Иванов", "registrationNumber", number.value(),
                "registryUrl", "https://registar.example.bg/registry/" + number.value(),
                "accountUrl", "https://registar.example.bg/account/registrations/" + id);
        var target = Optional.<NotificationTarget>of(new NotificationTarget.ForRegistryRecord(id));
        verify(sendNotification).sendUsingTemplate(target, NotificationChannel.INTERNAL_INBOX, Optional.empty(),
                "REGISTRY_RECORD_REGISTERED", params, ACTOR);
        verify(sendNotification).sendUsingTemplate(target, NotificationChannel.EMAIL, Optional.of("ivan@example.bg"),
                "REGISTRY_RECORD_REGISTERED", params, ACTOR);
    }
}
