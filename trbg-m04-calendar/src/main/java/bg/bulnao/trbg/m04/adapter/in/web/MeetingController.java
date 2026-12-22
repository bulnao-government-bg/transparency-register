package bg.bulnao.trbg.m04.adapter.in.web;

import bg.bulnao.trbg.kernel.Actor;
import bg.bulnao.trbg.kernel.DomainException;
import bg.bulnao.trbg.kernel.RegistryIdentifier;
import bg.bulnao.trbg.m01.domain.RegistrationNumber;
import bg.bulnao.trbg.m01.port.in.FindMyRegistryRecords;
import bg.bulnao.trbg.m04.domain.*;
import bg.bulnao.trbg.m04.port.in.AmendMeeting;
import bg.bulnao.trbg.m04.port.in.FindMeeting;
import bg.bulnao.trbg.m04.port.in.SubmitMeeting;
import bg.bulnao.trbg.m08.adapter.in.security.CurrentActor;
import bg.bulnao.trbg.m08.domain.UserAccount;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * REST адаптер за М04. Писането (подаване/корекция на среща — оттегляне НЕ е
 * позволено, само корекция в 3-дневния прозорец) е достъпно само за
 * институционалната страна по чл. 5 — {@code CALENDAR_USER} и
 * {@code INSTITUTION_ADMIN} наравно — представителят на интереси НЯМА право
 * да въвежда срещи (виж {@code SecurityConfig.MEETING_WRITE_ROLES} в
 * trbg-app); четенето е за всеки логнат потребител, но самостоятелно регистрираните виждат само
 * срещите, на които участват техни партиди, а е-пощата на участниците — само институцията,
 * протоколирала срещата. Извършителят идва от Spring Security
 * контекста ({@link CurrentActor}); органът по чл. 5 ({@code authorityBodyCode})
 * се взима от текущата сесия ({@link CurrentActor#currentAuthorityBodyCode()}), НЕ от
 * request body — клиентът не може да подаде среща от името на чужда
 * институция дори с манипулиран payload (същия принцип като
 * {@code InstitutionUserController}).
 */
@RestController
@RequestMapping("/api/v1/meetings")
class MeetingController {

    private final SubmitMeeting submitMeeting;
    private final AmendMeeting amendMeeting;
    private final FindMeeting findMeeting;
    private final FindMyRegistryRecords findMyRegistryRecords;

    MeetingController(SubmitMeeting submitMeeting, AmendMeeting amendMeeting, FindMeeting findMeeting,
                       FindMyRegistryRecords findMyRegistryRecords) {
        this.submitMeeting = submitMeeting;
        this.amendMeeting = amendMeeting;
        this.findMeeting = findMeeting;
        this.findMyRegistryRecords = findMyRegistryRecords;
    }

    @PostMapping
    ResponseEntity<MeetingNumberResponse> submit(@RequestBody MeetingRequest request) {
        MeetingNumber number = submitMeeting.submit(
                CurrentActor.currentAuthorityBodyCode(), request.meetingDate(), request.officialAttendees(),
                MeetingRequestMapper.toAttendees(request.attendees()), request.topic(), draftActReference(request),
                Optional.ofNullable(request.desiredImpact()),
                Optional.ofNullable(request.previousMeetingNumber()).map(MeetingNumber::of), CurrentActor.require());
        return ResponseEntity.ok(new MeetingNumberResponse(number.value()));
    }

    @PostMapping("/{id}/amend")
    ResponseEntity<Void> amend(@PathVariable String id, @RequestBody MeetingRequest request) {
        RegistryIdentifier meetingId = RegistryIdentifier.of(id);
        requireOwnMeeting(meetingId);
        amendMeeting.amend(meetingId, request.meetingDate(), request.officialAttendees(),
                MeetingRequestMapper.toAttendees(request.attendees()), request.topic(), draftActReference(request),
                Optional.ofNullable(request.desiredImpact()),
                Optional.ofNullable(request.previousMeetingNumber()).map(MeetingNumber::of), CurrentActor.require());
        return ResponseEntity.ok().build();
    }

    /** Среща на СОБСТВЕНАТА институция — огледално на
     * {@code PartnerMeetingController#requireOwnMeeting} (виж код ревюто от 2026-09-05:
     * до тази проверка CALENDAR_USER на институция А можеше да коригира среща на
     * институция Б само с познаване на ID-то). */
    private void requireOwnMeeting(RegistryIdentifier meetingId) {
        Meeting meeting = findMeeting.findById(meetingId)
                .orElseThrow(() -> new DomainException("Няма среща с идентификатор " + meetingId));
        if (!meeting.authorityBodyCode().equals(CurrentActor.currentAuthorityBodyCode())) {
            throw new DomainException("Тази среща не принадлежи на вашата институция.");
        }
    }

    @GetMapping("/{id}")
    ResponseEntity<MeetingResponse> findById(@PathVariable String id) {
        return findMeeting.findById(RegistryIdentifier.of(id))
                .filter(this::visibleToCurrentUser)
                .map(m -> toResponse(m, findMeeting.registeredAt(m.id()).orElse(null)))
                .map(ResponseEntity::ok).orElseGet(() -> ResponseEntity.notFound().build());
    }

    @GetMapping("/by-number/{meetingNumber}")
    ResponseEntity<MeetingResponse> findByNumber(@PathVariable String meetingNumber) {
        return findMeeting.findByMeetingNumber(MeetingNumber.of(meetingNumber))
                .filter(this::visibleToCurrentUser)
                .map(m -> toResponse(m, findMeeting.registeredAt(m.id()).orElse(null)))
                .map(ResponseEntity::ok).orElseGet(() -> ResponseEntity.notFound().build());
    }

    @GetMapping
    List<MeetingResponse> list(@RequestParam(required = false) String authorityBodyCode) {
        List<Meeting> meetings = authorityBodyCode == null
                ? findMeeting.findAll() : findMeeting.findByAuthorityBodyCode(authorityBodyCode);
        // Вътрешната справка носи повече от публичната (М06), затова самостоятелно регистриран
        // потребител вижда само срещите на своите партиди — и когато сам подаде authorityBodyCode.
        if (isSelfSignupUser()) {
            meetings = scopedToOwnRegistrations(meetings);
        }
        // registeredAt() чете пълната journal chain (М12) — пресметнато ТУК веднъж на среща,
        // не в самия Comparator (там се вика O(N log N) пъти) нито повторно в toResponse
        // (виж код ревюто от 2026-09-05).
        return meetings.stream()
                .map(m -> Map.entry(m, findMeeting.registeredAt(m.id()).orElse(null)))
                .sorted(Comparator.comparing((Map.Entry<Meeting, Instant> e) -> e.getValue() == null ? Instant.MIN : e.getValue()).reversed())
                .map(e -> toResponse(e.getKey(), e.getValue()))
                .toList();
    }

    /** Чужда среща се отговаря с 404, за да не се издава съществуването ѝ. */
    private boolean visibleToCurrentUser(Meeting meeting) {
        return !isSelfSignupUser() || !scopedToOwnRegistrations(List.of(meeting)).isEmpty();
    }

    private static boolean isSelfSignupUser() {
        return UserAccount.SELF_SIGNUP_ROLES.contains(CurrentActor.require().role());
    }

    private static List<Attendee> visibleAttendees(Meeting meeting) {
        if (CurrentActor.authorityBodyCodeIfAny().filter(meeting.authorityBodyCode()::equals).isPresent()) {
            return meeting.attendees();
        }
        return meeting.attendees().stream()
                .map(a -> new Attendee(a.fullName(), null, a.legalEntityName(), a.registrationNumber()))
                .toList();
    }

    /** Само срещите с поне един присъствал, чийто рег. номер е сред партидите, достъпни на
     * текущия потребител ({@code FindMyRegistryRecords} — покрива и упълномощено лице на
     * няколко представителя, не само собствената партида по самоличност). */
    private List<Meeting> scopedToOwnRegistrations(List<Meeting> meetings) {
        Set<String> myRegistrationNumbers = findMyRegistryRecords
                .findAccessibleBy(CurrentActor.currentAccountId(), CurrentActor.currentPersonIdentifier())
                .stream()
                .map(r -> r.registrationNumber().map(RegistrationNumber::value))
                .flatMap(Optional::stream)
                .collect(Collectors.toSet());
        return filterByRegistrationNumbers(meetings, myRegistrationNumbers);
    }

    /** Изолирана от {@link CurrentActor} (статичен Security контекст) за да е директно unit-тестваема. */
    static List<Meeting> filterByRegistrationNumbers(List<Meeting> meetings, Set<String> registrationNumbers) {
        return meetings.stream()
                .filter(m -> m.attendees().stream()
                        .anyMatch(a -> a.registrationNumber().map(registrationNumbers::contains).orElse(false)))
                .toList();
    }

    private static DraftActReference draftActReference(MeetingRequest r) {
        return MeetingRequestMapper.toDraftActReference(r.nationalAssemblySignature(), r.pokConsultationNumber(),
                r.actType(), r.actLink(), r.actDescription());
    }

    private MeetingResponse toResponse(Meeting m, Instant registeredAt) {
        return new MeetingResponse(m.id().toString(), m.authorityBodyCode(), m.meetingNumber().value(),
                m.previousMeetingNumber().map(MeetingNumber::value).orElse(null), m.meetingDate(),
                m.officialAttendees(), visibleAttendees(m), m.topic(),
                m.draftActReference().nationalAssemblySignature().orElse(null),
                m.draftActReference().pokConsultationNumber().orElse(null),
                m.draftActReference().actType().orElse(null),
                m.draftActReference().actLink().orElse(null),
                m.draftActReference().actDescription().orElse(null),
                m.desiredImpact().orElse(null),
                registeredAt);
    }

    record MeetingRequest(LocalDate meetingDate, List<OfficialAttendee> officialAttendees,
                           List<MeetingRequestMapper.AttendeeRequest> attendees, String topic,
                           String nationalAssemblySignature, String pokConsultationNumber, String actType,
                           String actLink, String actDescription, String desiredImpact, String previousMeetingNumber) {
    }

    record MeetingNumberResponse(String meetingNumber) {
    }

    record MeetingResponse(String id, String authorityBodyCode, String meetingNumber, String previousMeetingNumber,
                            LocalDate meetingDate, List<OfficialAttendee> officialAttendees,
                            List<Attendee> attendees, String topic, String nationalAssemblySignature,
                            String pokConsultationNumber, String actType, String actLink, String actDescription,
                            String desiredImpact, java.time.Instant registeredAt) {
    }
}

