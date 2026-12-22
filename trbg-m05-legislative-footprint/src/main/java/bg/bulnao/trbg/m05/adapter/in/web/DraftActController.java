package bg.bulnao.trbg.m05.adapter.in.web;

import bg.bulnao.trbg.kernel.Actor;
import bg.bulnao.trbg.kernel.DomainException;
import bg.bulnao.trbg.kernel.RegistryIdentifier;
import bg.bulnao.trbg.m04.domain.Meeting;
import bg.bulnao.trbg.m04.domain.MeetingNumber;
import bg.bulnao.trbg.m04.port.in.FindMeeting;
import bg.bulnao.trbg.m05.domain.DraftAct;
import bg.bulnao.trbg.m05.domain.DraftActFootprint;
import bg.bulnao.trbg.m05.port.in.FindDraftActs;
import bg.bulnao.trbg.m05.port.in.LinkMeetingToDraftAct;
import bg.bulnao.trbg.m05.port.in.RegisterDraftAct;
import bg.bulnao.trbg.m05.port.in.UnlinkMeetingFromDraftAct;
import bg.bulnao.trbg.m08.adapter.in.security.CurrentActor;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * REST адаптер за М05. Отбелязването по чл. 11, ал. 1 е за оправомощени лица
 * на органите по чл. 5 — извършителят идва от Spring Security контекста
 * ({@link CurrentActor}); публичната визуализация на отпечатъка е задача на
 * М06/М07, не на този контролер (виж SecurityConfig в trbg-app за ролите,
 * допуснати до write операциите тук).
 *
 * <p>Свързване и разкачане — само за срещи на собствената институция (виж {@code requireOwnMeeting}).
 *
 * <p>Списъкът по подразбиране ({@code GET /api/v1/draft-acts}, без параметри) е ИНСТИТУЦИОНАЛНО
 * скоупнат — само проектите, регистрирани от органа по чл. 5 на текущата сесия (експертите
 * виждат общ пул на своята институция, не глобалния регистър — виж коментара на
 * {@code FindDraftActs#findByAuthorityBodyCode}). Глобалният регистър ({@code ?scope=all}) остава
 * достъпен само за целите на СВЪРЗВАНЕ (акт може да реферира среща от друга институция и обратно)
 * — same принцип като {@code CurrentActor.currentAuthorityBodyCode()} в {@code MeetingController}: органът идва
 * от сесията, не от клиента.
 */
@RestController
@RequestMapping("/api/v1/draft-acts")
class DraftActController {

    private final RegisterDraftAct registerDraftAct;
    private final LinkMeetingToDraftAct linkMeetingToDraftAct;
    private final UnlinkMeetingFromDraftAct unlinkMeetingFromDraftAct;
    private final FindDraftActs findDraftActs;
    private final FindMeeting findMeeting;

    DraftActController(RegisterDraftAct registerDraftAct, LinkMeetingToDraftAct linkMeetingToDraftAct,
                        UnlinkMeetingFromDraftAct unlinkMeetingFromDraftAct, FindDraftActs findDraftActs,
                        FindMeeting findMeeting) {
        this.registerDraftAct = registerDraftAct;
        this.linkMeetingToDraftAct = linkMeetingToDraftAct;
        this.unlinkMeetingFromDraftAct = unlinkMeetingFromDraftAct;
        this.findDraftActs = findDraftActs;
        this.findMeeting = findMeeting;
    }

    @PostMapping
    ResponseEntity<IdResponse> register(@Valid @RequestBody RegisterDraftActRequest request) {
        RegistryIdentifier id = registerDraftAct.register(request.actType(), Optional.ofNullable(request.identifier()),
                Optional.ofNullable(request.title()), request.publicationUrl(), CurrentActor.currentAuthorityBodyCode(),
                CurrentActor.require());
        return ResponseEntity.ok(new IdResponse(id.toString()));
    }

    @PostMapping("/{id}/link-meeting")
    ResponseEntity<Void> linkMeeting(@PathVariable String id, @Valid @RequestBody LinkMeetingRequest request) {
        requireOwnMeeting(id, MeetingNumber.of(request.meetingNumber()));
        linkMeetingToDraftAct.link(RegistryIdentifier.of(id), MeetingNumber.of(request.meetingNumber()), CurrentActor.require());
        return ResponseEntity.ok().build();
    }

    /** Разкачване (корекция на грешно свързване) — чл. 11 от Наредбата; до 3 дни от свързването,
     * след това само с ADMINISTRATOR (виж {@code DraftActService#unlink}). */
    @DeleteMapping("/{id}/link-meeting/{meetingNumber}")
    ResponseEntity<Void> unlinkMeeting(@PathVariable String id, @PathVariable String meetingNumber) {
        requireOwnMeeting(id, MeetingNumber.of(meetingNumber));
        unlinkMeetingFromDraftAct.unlink(RegistryIdentifier.of(id), MeetingNumber.of(meetingNumber), CurrentActor.require());
        return ResponseEntity.ok().build();
    }

    /**
     * Свързването и разкачането пращат писмо до присъствалите на срещата, затова институцията ги
     * прави само за СВОИТЕ срещи (актът може да е на друга). Служителите на Сметната палата не са
     * ограничени. Оттеглена среща вече няма институция — тогава решава собственикът на акта.
     */
    private void requireOwnMeeting(String draftActId, MeetingNumber meetingNumber) {
        Actor.Role role = CurrentActor.require().role();
        if (role == Actor.Role.ADMINISTRATOR || role == Actor.Role.AUDIT_OFFICE_OFFICIAL) {
            return;
        }
        Optional<String> owner = findMeeting.findByMeetingNumber(meetingNumber).map(Meeting::authorityBodyCode)
                .or(() -> findDraftActs.findById(RegistryIdentifier.of(draftActId))
                        .flatMap(DraftAct::registeredByAuthorityBodyCode));
        if (owner.isEmpty() || !owner.equals(CurrentActor.authorityBodyCodeIfAny())) {
            throw new DomainException("Свързвате и разкачате само срещи на Вашата институция.");
        }
    }

    @GetMapping("/{id}")
    ResponseEntity<DraftActResponse> findById(@PathVariable String id) {
        return findDraftActs.findById(RegistryIdentifier.of(id))
                .map(d -> toResponse(d, findDraftActs.registeredAt(d.id()).orElse(null)))
                .map(ResponseEntity::ok).orElseGet(() -> ResponseEntity.notFound().build());
    }

    @GetMapping("/{id}/footprint")
    ResponseEntity<FootprintResponse> footprint(@PathVariable String id) {
        return findDraftActs.footprint(RegistryIdentifier.of(id))
                .map(this::toFootprintResponse).map(ResponseEntity::ok).orElseGet(() -> ResponseEntity.notFound().build());
    }

    /**
     * {@code linkedMeetingNumber} — обратната посока по чл. 11, ал. 2 (кои проекти реферират дадена
     * среща), ползвана от MeetingDetailPage за секцията "Обвързани проекти на актове" — глобално, без
     * институционален филтър (среща може да е свързана с акт, регистриран от друга институция).
     * {@code scope=all} — глобалният регистър, само за picker-а при свързване (виж класния коментар);
     * без параметри — институционалният списък по подразбиране (сортиран по дата на регистриране,
     * най-новите първи).
     */
    @GetMapping
    List<DraftActResponse> list(@RequestParam(required = false) String linkedMeetingNumber,
                                 @RequestParam(required = false) String scope) {
        List<DraftAct> acts;
        if (linkedMeetingNumber != null) {
            acts = findDraftActs.findByLinkedMeetingNumber(MeetingNumber.of(linkedMeetingNumber));
        } else if ("all".equals(scope)) {
            acts = findDraftActs.findAll();
        } else {
            acts = findDraftActs.findByAuthorityBodyCode(CurrentActor.currentAuthorityBodyCode());
        }
        // registeredAt() чете пълната journal chain (М12) — пресметнато веднъж на акт тук,
        // не в самия Comparator (там се вика O(N log N) пъти) нито повторно в toResponse
        // (виж код ревюто от 2026-09-05).
        return acts.stream()
                .map(a -> Map.entry(a, findDraftActs.registeredAt(a.id()).orElse(null)))
                .sorted(Comparator.comparing((Map.Entry<DraftAct, Instant> e) -> e.getValue() == null ? Instant.MIN : e.getValue()).reversed())
                .map(e -> toResponse(e.getKey(), e.getValue()))
                .toList();
    }

    private DraftActResponse toResponse(DraftAct d, Instant registeredAt) {
        List<LinkedMeetingView> linkedMeetings = findDraftActs.linkedMeetings(d.id()).stream()
                .map(l -> new LinkedMeetingView(l.meetingNumber().value(), l.linkedAt()))
                .toList();
        return new DraftActResponse(d.id().toString(), d.actType(), d.identifier().orElse(null), d.title().orElse(null),
                d.publicationUrl(), d.linkedMeetingNumbers().stream().map(MeetingNumber::value).toList(),
                linkedMeetings, registeredAt);
    }

    private FootprintResponse toFootprintResponse(DraftActFootprint footprint) {
        List<String> meetingTopics = footprint.meetings().stream().map(Meeting::topic).toList();
        DraftAct d = footprint.draftAct();
        return new FootprintResponse(toResponse(d, findDraftActs.registeredAt(d.id()).orElse(null)), meetingTopics);
    }

    record RegisterDraftActRequest(@NotBlank String actType, String identifier, String title,
                                    @NotBlank String publicationUrl) {
    }

    record LinkMeetingRequest(@NotBlank String meetingNumber) {
    }

    record IdResponse(String id) {
    }

    record DraftActResponse(String id, String actType, String identifier, String title, String publicationUrl,
                             List<String> linkedMeetingNumbers, List<LinkedMeetingView> linkedMeetings,
                             Instant registeredAt) {
    }

    /** Свързана среща + момент на свързване ({@code linkedAt} може да е null за мигрирани редове). */
    record LinkedMeetingView(String meetingNumber, Instant linkedAt) {
    }

    record FootprintResponse(DraftActResponse draftAct, List<String> meetingTopics) {
    }
}
