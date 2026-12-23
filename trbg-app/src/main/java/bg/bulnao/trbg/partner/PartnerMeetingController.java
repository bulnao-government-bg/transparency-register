package bg.bulnao.trbg.partner;

import bg.bulnao.trbg.m04.adapter.in.web.MeetingRequestMapper;
import bg.bulnao.trbg.m04.domain.*;
import bg.bulnao.trbg.m04.port.in.AmendMeeting;
import bg.bulnao.trbg.m04.port.in.FindMeeting;
import bg.bulnao.trbg.m04.port.in.SubmitMeeting;
import bg.bulnao.trbg.m08.adapter.in.security.CurrentPartner;
import bg.bulnao.trbg.m08.adapter.in.security.PartnerPrincipal;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Stream;

/**
 * Партньорски API за протоколиране на срещи (чл. 10) от информационната система на
 * орган по чл. 5 — виж {@code docs/partner-api.md}. Тънък адаптер над
 * {@link SubmitMeeting}/{@link AmendMeeting}; органът идва от токена (НЕ от тялото),
 * извършителят в журнала е {@code Actor.InstitutionSystem}. Всеки {@code POST} е
 * идемпотентен по {@code Idempotency-Key} ({@link PartnerIdempotency}).
 */
@RestController
@RequestMapping("/api/v1/partner/meetings")
class PartnerMeetingController {

    private final SubmitMeeting submitMeeting;
    private final AmendMeeting amendMeeting;
    private final FindMeeting findMeeting;
    private final PartnerIdempotency idempotency;

    PartnerMeetingController(SubmitMeeting submitMeeting, AmendMeeting amendMeeting, FindMeeting findMeeting,
                             PartnerIdempotency idempotency) {
        this.submitMeeting = submitMeeting;
        this.amendMeeting = amendMeeting;
        this.findMeeting = findMeeting;
        this.idempotency = idempotency;
    }

    @PostMapping
    ResponseEntity<Object> submit(@RequestHeader("Idempotency-Key") String idempotencyKey,
                                   HttpServletRequest httpRequest, @RequestBody PartnerMeetingRequest request) {
        PartnerPrincipal partner = CurrentPartner.require();
        return idempotency.apply(idempotencyKey, partner.clientId(), httpRequest, request,
                request.operatorReference(), () -> {
            MeetingNumber number = submitMeeting.submit(partner.authorityBodyCode(), request.meetingDate(),
                    request.officialAttendees(), MeetingRequestMapper.toAttendees(request.attendees()), request.topic(),
                    draftActReference(request), Optional.ofNullable(request.desiredImpact()),
                    Optional.ofNullable(request.previousMeetingNumber()).map(MeetingNumber::of),
                    partner.actor(request.operatorReference()));
            return new MeetingNumberResponse(number.value());
        });
    }

    @PostMapping("/{meetingNumber}/amend")
    ResponseEntity<Object> amend(@PathVariable String meetingNumber,
                                  @RequestHeader("Idempotency-Key") String idempotencyKey,
                                  HttpServletRequest httpRequest, @RequestBody PartnerMeetingRequest request) {
        PartnerPrincipal partner = CurrentPartner.require();
        Meeting meeting = requireOwnMeeting(partner, meetingNumber);
        return idempotency.apply(idempotencyKey, partner.clientId(), httpRequest, request,
                request.operatorReference(), () -> {
            amendMeeting.amend(meeting.id(), request.meetingDate(), request.officialAttendees(),
                    MeetingRequestMapper.toAttendees(request.attendees()), request.topic(),
                    amendedDraftActReference(request, meeting), Optional.ofNullable(request.desiredImpact()),
                    amendedPreviousMeetingNumber(request, meeting),
                    partner.actor(request.operatorReference()));
            return new MeetingNumberResponse(meeting.meetingNumber().value());
        });
    }

    @GetMapping
    List<MeetingView> list() {
        return findMeeting.findByAuthorityBodyCode(CurrentPartner.require().authorityBodyCode()).stream()
                .map(this::toView).toList();
    }

    @GetMapping("/{meetingNumber}")
    MeetingView findByNumber(@PathVariable String meetingNumber) {
        return toView(requireOwnMeeting(CurrentPartner.require(), meetingNumber));
    }

    /** Среща на СОБСТВЕНАТА институция — иначе 404 (не издаваме съществуването на чужди срещи). */
    private Meeting requireOwnMeeting(PartnerPrincipal partner, String meetingNumber) {
        return findMeeting.findByMeetingNumber(MeetingNumber.of(meetingNumber))
                .filter(m -> m.authorityBodyCode().equals(partner.authorityBodyCode()))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "Няма среща %s за вашата институция.".formatted(meetingNumber)));
    }

    private static DraftActReference draftActReference(PartnerMeetingRequest r) {
        return MeetingRequestMapper.toDraftActReference(r.nationalAssemblySignature(), r.pokConsultationNumber(),
                r.actType(), r.actLink(), r.actDescription());
    }

    /** Корекция без нито едно поле за акта пази записаното; поне едно подадено (и празен низ) замества всичките —
     * иначе старият номер би останал до новия. */
    static DraftActReference amendedDraftActReference(PartnerMeetingRequest r, Meeting meeting) {
        boolean omitted = Stream.of(r.nationalAssemblySignature(), r.pokConsultationNumber(), r.actType(),
                r.actLink(), r.actDescription()).allMatch(Objects::isNull);
        return omitted ? meeting.draftActReference() : draftActReference(r);
    }

    /** Пропуснато поле пази записаната връзка; празен низ я изчиства — както при данните за акта. */
    static Optional<MeetingNumber> amendedPreviousMeetingNumber(PartnerMeetingRequest r, Meeting meeting) {
        return r.previousMeetingNumber() == null ? meeting.previousMeetingNumber()
                : Optional.of(r.previousMeetingNumber()).filter(n -> !n.isBlank()).map(MeetingNumber::of);
    }

    private MeetingView toView(Meeting m) {
        return new MeetingView(m.meetingNumber().value(), m.authorityBodyCode(), m.meetingDate(),
                m.previousMeetingNumber().map(MeetingNumber::value).orElse(null), m.officialAttendees(), m.attendees(),
                m.topic(), m.draftActReference().nationalAssemblySignature().orElse(null),
                m.draftActReference().pokConsultationNumber().orElse(null),
                m.draftActReference().actType().orElse(null), m.draftActReference().actLink().orElse(null),
                m.draftActReference().actDescription().orElse(null), m.desiredImpact().orElse(null), findMeeting.registeredAt(m.id()).orElse(null));
    }

    record PartnerMeetingRequest(LocalDate meetingDate, List<OfficialAttendee> officialAttendees,
                                  List<MeetingRequestMapper.AttendeeRequest> attendees, String topic,
                                  String nationalAssemblySignature, String pokConsultationNumber, String actType,
                                  String actLink, String actDescription, String desiredImpact,
                                  String previousMeetingNumber, String operatorReference) {
    }

    record MeetingNumberResponse(String meetingNumber) {
    }

    record MeetingView(String meetingNumber, String authorityBodyCode, LocalDate meetingDate, String previousMeetingNumber,
                        List<OfficialAttendee> officialAttendees, List<Attendee> attendees, String topic,
                        String nationalAssemblySignature, String pokConsultationNumber, String actType,
                        String actLink, String actDescription, String desiredImpact, Instant registeredAt) {
    }
}
