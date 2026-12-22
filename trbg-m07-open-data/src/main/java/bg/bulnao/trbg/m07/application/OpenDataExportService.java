package bg.bulnao.trbg.m07.application;

import bg.bulnao.trbg.kernel.Csv;
import bg.bulnao.trbg.kernel.PayloadJson;
import bg.bulnao.trbg.m04.domain.OfficialAttendee;
import bg.bulnao.trbg.m06.domain.PublicAttendee;
import bg.bulnao.trbg.m06.domain.PublicDraftAct;
import bg.bulnao.trbg.m06.domain.PublicLinkedDraftAct;
import bg.bulnao.trbg.m06.domain.PublicMeeting;
import bg.bulnao.trbg.m06.domain.PublicRegistryEntry;
import bg.bulnao.trbg.m06.port.in.SearchPublicRegistry;
import bg.bulnao.trbg.m06.port.in.ViewPublicCalendar;
import bg.bulnao.trbg.m07.domain.ExportedDataset;
import bg.bulnao.trbg.m07.domain.OpenDataFormat;
import bg.bulnao.trbg.m07.port.in.ExportOpenData;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Изчислява наборите от отворени данни при поискване — директно върху публичните
 * портове на М06 (регистрови партиди, срещи). Контролът по чл. 20 ЗППИ е вече приложен
 * от М06 при изграждането на публичните DTO-та — тук само се сериализира резултатът в
 * JSON/CSV, без допълнителна обработка на данните.
 */
@Service
public class OpenDataExportService implements ExportOpenData {

    private final SearchPublicRegistry searchPublicRegistry;
    private final ViewPublicCalendar viewPublicCalendar;

    public OpenDataExportService(SearchPublicRegistry searchPublicRegistry, ViewPublicCalendar viewPublicCalendar) {
        this.searchPublicRegistry = searchPublicRegistry;
        this.viewPublicCalendar = viewPublicCalendar;
    }

    @Override
    public ExportedDataset registryEntries(OpenDataFormat format) {
        List<PublicRegistryEntry> entries = searchPublicRegistry.findAll();
        return switch (format) {
            case JSON -> new ExportedDataset("registry-entries.json", "application/json", PayloadJson.serializeWithIsoDates(entries));
            case CSV -> new ExportedDataset("registry-entries.csv", "text/csv", registryEntriesCsv(entries));
        };
    }

    @Override
    public ExportedDataset meetings(OpenDataFormat format) {
        List<PublicMeeting> meetings = viewPublicCalendar.allMeetings();
        return switch (format) {
            case JSON -> new ExportedDataset("meetings.json", "application/json", PayloadJson.serializeWithIsoDates(meetings));
            case CSV -> new ExportedDataset("meetings.csv", "text/csv", meetingsCsv(meetings));
        };
    }

    private static String registryEntriesCsv(List<PublicRegistryEntry> entries) {
        StringBuilder csv = new StringBuilder();
        // declared_draft_acts добавена — CSV износът пропускаше поле, което JSON износът на
        // СЪЩИЯ dataset включва (виж код ревюто от 2026-09-05).
        csv.append("registration_number,entry_type,status,name,representatives,")
                .append("registration_code,policy_area_codes,area_of_interest_codes,compensated,declared_draft_acts,")
                .append("registered_at,deregistered_at,")
                // новите колони са накрая, за да не се разместят старите при потребителите на набора
                .append("principal_name,principal_registration_code,principal_country,previous_registration_numbers\n");
        for (PublicRegistryEntry e : entries) {
            row(csv, e.registrationNumber(), string(e.entryType()), string(e.status()), e.name(),
                    String.join("; ", e.representatives()), e.registrationCode(),
                    String.join("; ", e.policyAreaCodes()), String.join("; ", e.areaOfInterestCodes()),
                    String.valueOf(e.compensated()), joinDraftActs(e.declaredDraftActs()),
                    e.registeredAt() == null ? "" : e.registeredAt().toString(),
                    e.deregisteredAt() == null ? "" : e.deregisteredAt().toString(),
                    e.principalName(), e.principalRegistrationCode(), e.principalCountry(),
                    String.join("; ", e.previousRegistrationNumbers()));
        }
        return csv.toString();
    }

    private static String meetingsCsv(List<PublicMeeting> meetings) {
        StringBuilder csv = new StringBuilder();
        // linked_draft_acts добавена — виж бележката в registryEntriesCsv по-горе.
        csv.append("meeting_number,previous_meeting_number,authority_body_code,meeting_date,official_attendees,")
                .append("attendees,topic,national_assembly_signature,pok_consultation_number,desired_impact,")
                .append("linked_draft_acts,attendee_registration_numbers\n");
        for (PublicMeeting m : meetings) {
            String officialAttendees = m.officialAttendees().stream()
                    .map(OfficialAttendee::fullName).collect(Collectors.joining("; "));
            String attendees = m.attendees().stream().map(OpenDataExportService::formatAttendee)
                    .collect(Collectors.joining("; "));
            String linkedDraftActs = joinActs(m.linkedDraftActs().stream(),
                    PublicLinkedDraftAct::identifier, PublicLinkedDraftAct::publicationUrl);
            String attendeeNumbers = m.attendees().stream().map(PublicAttendee::registrationNumber)
                    .flatMap(Optional::stream).collect(Collectors.joining("; "));
            row(csv, m.meetingNumber(), m.previousMeetingNumber().orElse(""), m.authorityBodyCode(),
                    String.valueOf(m.meetingDate()), officialAttendees, attendees, m.topic(),
                    m.nationalAssemblySignature().orElse(""), m.pokConsultationNumber().orElse(""),
                    m.desiredImpact().orElse(""), linkedDraftActs, attendeeNumbers);
        }
        return csv.toString();
    }

    private static String formatAttendee(PublicAttendee a) {
        String suffix = a.legalEntityName().map(n -> " (" + n + ")").orElse("");
        return a.fullName() + suffix;
    }

    private static String joinDraftActs(List<PublicDraftAct> draftActs) {
        return joinActs(draftActs.stream(), PublicDraftAct::actId, PublicDraftAct::actLink);
    }

    /** Акт без номер излиза с препратката си; без нито едно от двете не излиза. */
    private static <T> String joinActs(Stream<T> acts, Function<T, String> number, Function<T, String> link) {
        return acts.map(a -> number.apply(a) != null ? number.apply(a) : link.apply(a))
                .filter(Objects::nonNull).collect(Collectors.joining("; "));
    }

    private static void row(StringBuilder csv, String... values) {
        csv.append(Csv.row(',', values)).append('\n');
    }

    private static String string(Object value) {
        return value == null ? "" : value.toString();
    }
}
