package bg.bulnao.trbg.m12.adapter.in.web;

import bg.bulnao.trbg.kernel.Actor;
import bg.bulnao.trbg.kernel.RegistryIdentifier;
import bg.bulnao.trbg.m12.domain.JournalRecord;
import bg.bulnao.trbg.m12.domain.JournalSearchCriteria;
import bg.bulnao.trbg.m12.domain.JournalSearchPage;
import bg.bulnao.trbg.m12.domain.LedgerIntegrityReport;
import bg.bulnao.trbg.m12.port.in.SearchJournal;
import bg.bulnao.trbg.m12.port.in.VerifyLedgerIntegrity;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.util.List;

/**
 * REST адаптер за административния екран "Одитен журнал" (back-office, ADMINISTRATOR-only —
 * виж SecurityConfig в trbg-app). Първият уеб адаптер на М12 — досега журналът се четеше
 * само програмно (М03 работен списък, М13 отчетност), без директен REST достъп.
 */
@RestController
@RequestMapping("/api/v1/journal")
class JournalController {

    private final SearchJournal searchJournal;
    private final VerifyLedgerIntegrity verifyLedgerIntegrity;

    JournalController(SearchJournal searchJournal, VerifyLedgerIntegrity verifyLedgerIntegrity) {
        this.searchJournal = searchJournal;
        this.verifyLedgerIntegrity = verifyLedgerIntegrity;
    }

    @GetMapping
    JournalSearchResponse search(@RequestParam(required = false) String aggregateId,
                                  @RequestParam(required = false) String eventType,
                                  @RequestParam(required = false) String actorIdentifier,
                                  @RequestParam(required = false) Instant from,
                                  @RequestParam(required = false) Instant to,
                                  @RequestParam(defaultValue = "0") int page,
                                  @RequestParam(defaultValue = "25") int size) {
        JournalSearchCriteria criteria = new JournalSearchCriteria(
                aggregateId != null && !aggregateId.isBlank() ? RegistryIdentifier.of(aggregateId) : null,
                eventType != null && !eventType.isBlank() ? eventType : null,
                actorIdentifier != null && !actorIdentifier.isBlank() ? actorIdentifier : null,
                from, to, page, size);
        return toResponse(searchJournal.search(criteria));
    }

    @GetMapping("/event-types")
    List<String> eventTypes() {
        return searchJournal.listEventTypes();
    }

    /** Обхожда всички вериги в журнала и проверява дали хешовете все още се връзват —
     * ръчно предизвикана проверка (аналогично на "Приложи 7-дневните срокове"/"Равнение с
     * външни регистри" в работния списък), не автоматична планирана задача. */
    @PostMapping("/verify-integrity")
    IntegrityResponse verifyIntegrity() {
        LedgerIntegrityReport report = verifyLedgerIntegrity.verify();
        return new IntegrityResponse(
                report.aggregatesChecked(),
                report.corruptedAggregateIds().stream().map(RegistryIdentifier::toString).toList(),
                report.intact(),
                report.checkedAt().toString());
    }

    private static JournalSearchResponse toResponse(JournalSearchPage page) {
        List<JournalEntryResponse> items = page.items().stream().map(JournalController::toEntry).toList();
        return new JournalSearchResponse(items, page.totalCount(), page.page(), page.size());
    }

    /** Огледални на {@code ROLE_LABELS} в двата фронтенда (trbg-web-public/AuthContext.jsx,
     * trbg-web-backoffice/AuthContext.jsx) — журналът е back-office-only екран, показван на
     * длъжностно лице, не самия потребител, затова превежда тук вместо да разчита на клиента. */
    private static final java.util.Map<Actor.Role, String> ROLE_LABELS = java.util.Map.of(
            Actor.Role.INTEREST_REPRESENTATIVE, "Представител на интереси",
            Actor.Role.LEGAL_REPRESENTATIVE, "Представител на интереси (юридическо лице)",
            Actor.Role.AUTHORIZED_PERSON, "Упълномощено лице",
            Actor.Role.INSTITUTION_ADMIN, "Администратор на институция по чл. 5",
            Actor.Role.CALENDAR_USER, "Служител на орган по чл. 5",
            Actor.Role.AUDIT_OFFICE_OFFICIAL, "Длъжностно лице на Сметната палата",
            Actor.Role.ADMINISTRATOR, "Администратор",
            Actor.Role.UNKNOWN, "премахната роля");

    private static JournalEntryResponse toEntry(JournalRecord r) {
        String actorLabel = switch (r.actor()) {
            case Actor.Person p -> p.identifier() + " (" + ROLE_LABELS.get(p.role()) + ")";
            case Actor.AutomatedSystem s -> s.name() + " (система)";
            case Actor.InstitutionSystem i -> "Орган по чл. 5 №" + i.authorityBodyCode() + " (информационна система)";
        };
        return new JournalEntryResponse(r.id().toString(), r.aggregateId().toString(), r.eventType(),
                r.payloadJson(), actorLabel, r.occurredAt().toString(), r.hash());
    }

    record JournalSearchResponse(List<JournalEntryResponse> items, long totalCount, int page, int size) {
    }

    record JournalEntryResponse(String id, String aggregateId, String eventType, String payloadJson,
                                 String actor, String occurredAt, String hash) {
    }

    record IntegrityResponse(int aggregatesChecked, List<String> corruptedAggregateIds, boolean intact,
                              String checkedAt) {
    }
}
