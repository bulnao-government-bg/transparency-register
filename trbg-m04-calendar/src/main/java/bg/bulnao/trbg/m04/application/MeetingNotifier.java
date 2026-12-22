package bg.bulnao.trbg.m04.application;

import bg.bulnao.trbg.kernel.Actor;
import bg.bulnao.trbg.kernel.RegistryIdentifier;
import bg.bulnao.trbg.m01.domain.RegistryRecord;
import bg.bulnao.trbg.m01.port.in.FindRegistryRecord;
import bg.bulnao.trbg.m04.domain.Attendee;
import bg.bulnao.trbg.m04.domain.DraftActReference;
import bg.bulnao.trbg.m04.domain.Meeting;
import bg.bulnao.trbg.m10.domain.NotificationChannel;
import bg.bulnao.trbg.m10.domain.NotificationTarget;
import bg.bulnao.trbg.m10.port.in.SendNotification;
import bg.bulnao.trbg.m11.domain.NomenclatureType;
import bg.bulnao.trbg.m11.domain.NomenclatureValue;
import bg.bulnao.trbg.m11.port.in.ReadNomenclature;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Уведомява присъствалите на среща (чл. 10 от Наредбата) при вписване, корекция и оттегляне:
 * е-писмо до всеки присъствал с е-адрес и до декларирания адрес на партидата на вписаните
 * представители на интереси (по регистрационен номер), без повторения и по едно писмо на
 * получател; плюс вътрешната кутия на тези партиди. Само публични данни + линк към портала —
 * е-адресите на присъствалите не са потвърдени (docs/email-notifications.md).
 *
 * <p>Също ползван от М05 (обвързване/разкачане на проект на акт) — със своите шаблони.
 * Никога не хвърля: {@code SendNotification} поглъща провала на доставката.
 */
@Component
public class MeetingNotifier {

    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd.MM.yyyy");

    private final SendNotification sendNotification;
    private final FindRegistryRecord findRegistryRecord;
    private final ReadNomenclature readNomenclature;
    private final String publicBaseUrl;

    public MeetingNotifier(SendNotification sendNotification, FindRegistryRecord findRegistryRecord,
                           ReadNomenclature readNomenclature, @Value("${trbg.public.base-url}") String publicBaseUrl) {
        this.sendNotification = sendNotification;
        this.findRegistryRecord = findRegistryRecord;
        this.readNomenclature = readNomenclature;
        this.publicBaseUrl = publicBaseUrl;
    }

    public void registered(Meeting meeting, Actor actor) {
        send(recipients(meeting.attendees()), "MEETING_REGISTERED", params(meeting), actor);
    }

    /** Настоящите присъствали получават актуалните данни; премахнатите (по е-адрес / партида) —
     * отделно писмо, че вече не са вписани като присъствали. */
    public void amended(Meeting meeting, List<Attendee> attendeesBefore, Actor actor) {
        Recipients now = recipients(meeting.attendees());
        Recipients removed = recipients(attendeesBefore).minus(now);
        Map<String, String> params = params(meeting);
        send(now, "MEETING_AMENDED", params, actor);
        send(removed, "MEETING_ATTENDEE_REMOVED", params, actor);
    }

    public void cancelled(Meeting meeting, String reason, Actor actor) {
        Map<String, String> params = params(meeting);
        params.put("reason", Objects.toString(reason, ""));
        send(recipients(meeting.attendees()), "MEETING_CANCELLED", params, actor);
    }

    /** За М05: срещата е обвързана с ({@code linked}) или разкачена от проект на акт (чл. 11, ал. 2).
     * {@code actTitle} — четимо наименование, {@code actUrl} — публикацията на проекта. */
    public void draftActLinkChanged(Meeting meeting, boolean linked, RegistryIdentifier draftActId, String actTitle,
                                    String actUrl, Actor actor) {
        Map<String, String> params = params(meeting);
        params.put("actTitle", Objects.toString(actTitle, ""));
        params.put("actUrl", Objects.toString(actUrl, ""));
        params.put("footprintUrl", publicBaseUrl + "/footprint/" + draftActId);
        send(recipients(meeting.attendees()), linked ? "DRAFT_ACT_LINKED" : "DRAFT_ACT_UNLINKED", params, actor);
    }

    private void send(Recipients recipients, String templateCode, Map<String, String> params, Actor actor) {
        for (RegistryIdentifier recordId : recipients.recordIds()) {
            sendNotification.sendUsingTemplate(Optional.of(new NotificationTarget.ForRegistryRecord(recordId)),
                    NotificationChannel.INTERNAL_INBOX, Optional.empty(), templateCode, params, actor);
        }
        for (Email email : recipients.emails().values()) {
            sendNotification.sendUsingTemplate(
                    email.recordId().map(id -> (NotificationTarget) new NotificationTarget.ForRegistryRecord(id)),
                    NotificationChannel.EMAIL, Optional.of(email.address()), templateCode, params, actor);
        }
    }

    /** Е-адресите (ключ — в малки букви, за да няма повторения) и партидите на присъствалите. */
    Recipients recipients(List<Attendee> attendees) {
        Map<String, Email> emails = new LinkedHashMap<>();
        Set<RegistryIdentifier> recordIds = new LinkedHashSet<>();
        for (Attendee attendee : attendees) {
            Optional<RegistryRecord> record = attendee.registrationNumber()
                    .filter(n -> !n.isBlank())
                    .flatMap(findRegistryRecord::findByRegistrationNumber);
            Optional<RegistryIdentifier> recordId = record.map(RegistryRecord::id);
            recordId.ifPresent(recordIds::add);
            Stream.of(attendee.email(), record.map(r -> r.particulars().email()).orElse(null))
                    .filter(e -> e != null && !e.isBlank())
                    .map(String::trim)
                    .forEach(e -> emails.merge(e.toLowerCase(Locale.ROOT), new Email(e, recordId),
                            (existing, added) -> existing.recordId().isPresent() ? existing : added));
        }
        return new Recipients(emails, recordIds);
    }

    private Map<String, String> params(Meeting meeting) {
        Map<String, String> params = new HashMap<>();
        params.put("meetingNumber", meeting.meetingNumber().value());
        params.put("meetingDate", DATE.format(meeting.meetingDate()));
        params.put("institution", institutionName(meeting.authorityBodyCode()));
        params.put("topic", meeting.topic());
        params.put("draftAct", describe(meeting.draftActReference()));
        params.put("meetingUrl", publicBaseUrl + "/calendar/meetings/" + meeting.meetingNumber().value());
        return params;
    }

    private static String describe(DraftActReference act) {
        String text = Stream.of(
                        act.nationalAssemblySignature().map(s -> "сигнатура в НС " + s),
                        act.pokConsultationNumber().map(s -> "консултация в ПОК " + s),
                        act.actDescription())
                .flatMap(Optional::stream)
                .filter(s -> !s.isBlank())
                .collect(Collectors.joining("; "));
        return text.isEmpty() ? "—" : text;
    }

    /** Наименованието от номенклатурата; при липса (изтеглена стойност) — самият код. */
    private String institutionName(String code) {
        return readNomenclature.activeOn(NomenclatureType.AREAOFINTEREST, LocalDate.now(ZoneId.of("Europe/Sofia")))
                .stream().filter(v -> v.code().equals(code)).map(NomenclatureValue::name).findFirst().orElse(code);
    }

    record Email(String address, Optional<RegistryIdentifier> recordId) {
    }

    record Recipients(Map<String, Email> emails, Set<RegistryIdentifier> recordIds) {

        /** Получателите, които ги няма в {@code other} — по е-адрес и по партида поотделно. */
        Recipients minus(Recipients other) {
            Map<String, Email> e = new LinkedHashMap<>(emails);
            e.keySet().removeAll(other.emails().keySet());
            Set<RegistryIdentifier> r = new LinkedHashSet<>(recordIds);
            r.removeAll(other.recordIds());
            return new Recipients(e, r);
        }
    }
}
