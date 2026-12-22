package bg.bulnao.trbg.m01.application;

import bg.bulnao.trbg.kernel.Actor;
import bg.bulnao.trbg.kernel.DomainEvent;
import bg.bulnao.trbg.kernel.RegistryIdentifier;
import bg.bulnao.trbg.m01.domain.*;
import bg.bulnao.trbg.m01.domain.event.InstitutionRepresentativesExported;
import bg.bulnao.trbg.m01.port.in.FindInstitutionRepresentatives.Representative;
import bg.bulnao.trbg.m01.port.out.RegistryRecordRepository;
import bg.bulnao.trbg.m12.port.in.AppendJournalEntry;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

/** Списъкът „Представители по моята институция“ (чл. 17, ал. 1, т. 1–2 ЗППИ): само вписани
 * партиди с кода на органа, CSV, годен за Excel и защитен от формули, и журнал при всеки експорт. */
class InstitutionRepresentativesServiceTest {

    private static final String BODY = "1000";
    private static final Actor ACTOR = Actor.AutomatedSystem.TRBG;

    private final RegistryRecordRepository repository = mock(RegistryRecordRepository.class);
    private final AppendJournalEntry journal = mock(AppendJournalEntry.class);
    private final InstitutionRepresentativesService service = new InstitutionRepresentativesService(repository, journal);

    private static RegistryRecord registered(String number, String firstName, String email, List<String> areas) {
        Person person = new Person("EGN", "1234567890", firstName, Optional.empty(), "Иванов");
        return RegistryRecord.restore(RegistryIdentifier.generate(), EntryType.NATURAL_PERSON,
                new NaturalPersonParticulars(person, email, "+359888000000", Optional.empty()), null,
                List.of("09"), areas,
                List.of(new DraftActReference("OTHER", Optional.empty(), Optional.empty(), "н/п")), RegistrationStatus.REGISTERED,
                RegistrationNumber.of(number), null, null, null);
    }

    @Test
    void list_keeps_only_registered_records_declaring_the_body_sorted_by_number() {
        when(repository.findByStatus(RegistrationStatus.REGISTERED)).thenReturn(List.of(
                registered("2600000000000002", "Петър", "p@example.bg", List.of("0100", BODY)),
                registered("2600000000000001", "Иван", "i@example.bg", List.of(BODY)),
                registered("2600000000000003", "Мария", "m@example.bg", List.of("0100"))));

        List<Representative> rows = service.list(BODY);

        assertThat(rows).extracting(Representative::registrationNumber)
                .containsExactly("2600000000000001", "2600000000000002");
        assertThat(rows.get(0).email()).isEqualTo("i@example.bg");
    }

    @Test
    void exportCsv_is_excel_friendly_neutralises_formulas_and_is_journaled() {
        when(repository.findByStatus(RegistrationStatus.REGISTERED)).thenReturn(List.of(
                registered("2600000000000001", "=HYPERLINK(\"x\")", "", List.of(BODY))));
        UUID accountId = UUID.randomUUID();

        String csv = service.exportCsv(BODY, accountId, ACTOR);

        assertThat(csv).startsWith("﻿Рег. №;Вид;Име / наименование;Е-поща;Вписан на\r\n");
        assertThat(csv).contains("2600000000000001;Физическо лице;\"'=HYPERLINK(\"\"x\"\") Иванов\";;\r\n");
        ArgumentCaptor<DomainEvent> event = ArgumentCaptor.forClass(DomainEvent.class);
        ArgumentCaptor<String> payload = ArgumentCaptor.forClass(String.class);
        verify(journal, times(1)).append(event.capture(), payload.capture());
        assertThat(event.getValue()).isInstanceOf(InstitutionRepresentativesExported.class);
        assertThat(event.getValue().aggregateId()).isEqualTo(RegistryIdentifier.of(accountId));
        assertThat(payload.getValue()).contains(BODY).contains("2600000000000001").doesNotContain("@");
    }

    @Test
    void list_is_not_journaled() {
        when(repository.findByStatus(RegistrationStatus.REGISTERED)).thenReturn(List.of());

        service.list(BODY);

        verify(journal, never()).append(org.mockito.ArgumentMatchers.any(), anyString());
    }
}
