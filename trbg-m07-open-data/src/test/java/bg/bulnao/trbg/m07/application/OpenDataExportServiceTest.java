package bg.bulnao.trbg.m07.application;

import bg.bulnao.trbg.m01.domain.EntryType;
import bg.bulnao.trbg.m01.domain.RegistrationStatus;
import bg.bulnao.trbg.m06.domain.PublicAttendee;
import bg.bulnao.trbg.m06.domain.PublicMeeting;
import bg.bulnao.trbg.m06.domain.PublicRegistryEntry;
import bg.bulnao.trbg.m06.port.in.SearchPublicRegistry;
import bg.bulnao.trbg.m06.port.in.ViewPublicCalendar;
import bg.bulnao.trbg.m07.domain.ExportedDataset;
import bg.bulnao.trbg.m07.domain.OpenDataFormat;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class OpenDataExportServiceTest {

    @Test
    void registry_entries_export_covers_json_and_csv() {
        SearchPublicRegistry searchPublicRegistry = mock(SearchPublicRegistry.class);
        ViewPublicCalendar viewPublicCalendar = mock(ViewPublicCalendar.class);

        PublicRegistryEntry entry = new PublicRegistryEntry("РИ-2026-000001", EntryType.NATURAL_PERSON,
                RegistrationStatus.REGISTERED, "Иван, Петров", List.of(), null, List.of("62.01"), List.of("АБ-01"), true,
                null, null, null, List.of());
        when(searchPublicRegistry.findAll()).thenReturn(List.of(entry));

        OpenDataExportService service = new OpenDataExportService(searchPublicRegistry, viewPublicCalendar);

        ExportedDataset json = service.registryEntries(OpenDataFormat.JSON);
        assertThat(json.contentType()).isEqualTo("application/json");
        assertThat(json.content()).contains("РИ-2026-000001");

        ExportedDataset csv = service.registryEntries(OpenDataFormat.CSV);
        assertThat(csv.contentType()).isEqualTo("text/csv");
        assertThat(csv.content()).contains("registration_number,entry_type,status");
        // comma inside the name must be quoted per RFC 4180
        assertThat(csv.content()).contains("\"Иван, Петров\"");
    }

    /** Акт без номер не излиза като „null“; възложителят и предишните вписвания са и в CSV (колони в края). */
    @Test
    void registry_csv_has_principal_and_previous_numbers_and_never_the_word_null() {
        SearchPublicRegistry searchPublicRegistry = mock(SearchPublicRegistry.class);
        var withLink = new bg.bulnao.trbg.m06.domain.PublicDraftAct("OTHER", null, "https://example.bg/a", "акт", null);
        var bare = new bg.bulnao.trbg.m06.domain.PublicDraftAct("OTHER", null, null, "акт", null);
        var numbered = new bg.bulnao.trbg.m06.domain.PublicDraftAct("SIGNNA", "54-354-01-1", null, "акт", null);
        when(searchPublicRegistry.findAll()).thenReturn(List.of(new PublicRegistryEntry("1", EntryType.LEGAL_ENTITY,
                RegistrationStatus.REGISTERED, "Фирма", List.of(), "123", List.of(), List.of(), true,
                "Възложител АД", "999", "BG", List.of(withLink, bare, numbered), null, null, List.of("7", "8"))));

        String[] lines = new OpenDataExportService(searchPublicRegistry, mock(ViewPublicCalendar.class))
                .registryEntries(OpenDataFormat.CSV).content().split("\n");

        assertThat(lines[0]).endsWith(",deregistered_at,principal_name,principal_registration_code,principal_country,previous_registration_numbers");
        assertThat(lines[1]).contains(",https://example.bg/a; 54-354-01-1,").endsWith(",Възложител АД,999,BG,7; 8")
                .doesNotContain("null");
    }

    @Test
    void meetings_csv_lists_attendee_registration_numbers_and_never_the_word_null() {
        ViewPublicCalendar viewPublicCalendar = mock(ViewPublicCalendar.class);
        var linked = new bg.bulnao.trbg.m06.domain.PublicLinkedDraftAct("OTHER", null, null, "https://example.bg/b", null);
        when(viewPublicCalendar.allMeetings()).thenReturn(List.of(new PublicMeeting("1", Optional.empty(), "X",
                LocalDate.of(2026, 11, 2), List.of(), List.of(
                        new PublicAttendee("А", Optional.empty(), Optional.of("2605000010000017")),
                        new PublicAttendee("Б", Optional.empty(), Optional.empty()),
                        new PublicAttendee("В", Optional.empty(), Optional.of("2605000010000025"))),
                "Тема", Optional.empty(), Optional.empty(), Optional.empty(), List.of(linked))));

        String[] lines = new OpenDataExportService(mock(SearchPublicRegistry.class), viewPublicCalendar)
                .meetings(OpenDataFormat.CSV).content().split("\n");

        assertThat(lines[0]).endsWith(",linked_draft_acts,attendee_registration_numbers");
        assertThat(lines[1]).endsWith(",https://example.bg/b,2605000010000017; 2605000010000025").doesNotContain("null");
    }

    @Test
    void meetings_export_flattens_attendees_into_csv() {
        SearchPublicRegistry searchPublicRegistry = mock(SearchPublicRegistry.class);
        ViewPublicCalendar viewPublicCalendar = mock(ViewPublicCalendar.class);

        PublicMeeting meeting = new PublicMeeting("СР-2026-000001", Optional.empty(), "ART5-001", LocalDate.now(),
                List.of(), List.of(new PublicAttendee("Мария Иванова", Optional.of("ООД Тест"), Optional.of("РИ-2026-000002"))),
                "Тема", Optional.empty(), Optional.empty(), Optional.empty(), List.of());
        when(viewPublicCalendar.allMeetings()).thenReturn(List.of(meeting));

        OpenDataExportService service = new OpenDataExportService(searchPublicRegistry, viewPublicCalendar);

        ExportedDataset csv = service.meetings(OpenDataFormat.CSV);
        assertThat(csv.content()).contains("СР-2026-000001");
        assertThat(csv.content()).contains("Мария Иванова (ООД Тест)");
    }
}
