package bg.bulnao.trbg.m03.adapter.in.web;

import bg.bulnao.trbg.kernel.DomainException;
import bg.bulnao.trbg.kernel.RegistryIdentifier;
import bg.bulnao.trbg.m03.domain.ReconciliationItem;
import bg.bulnao.trbg.m03.domain.ReconciliationRun;
import bg.bulnao.trbg.m03.port.in.ReconcileExternalRegistries;
import bg.bulnao.trbg.m08.adapter.in.security.CurrentActor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Равнение с външните регистри (чл. 5, ал. 9 от Наредбата): пускане с преглед, списък и
 * подробности на пусканията, прилагане на избраните партиди. Достъп само за ADMINISTRATOR
 * (виж {@code SecurityConfig}).
 */
@RestController
@RequestMapping("/api/v1/reconciliation")
class ReconciliationController {

    private final ReconcileExternalRegistries reconcile;

    ReconciliationController(ReconcileExternalRegistries reconcile) {
        this.reconcile = reconcile;
    }

    public record RunSummary(UUID id, ReconciliationRun.Kind kind, ReconciliationRun.Status status,
                             String startedBy, Instant startedAt, Instant finishedAt,
                             int total, int processed, long actionableCount) {}

    public record ItemResponse(String recordId, String subjectName, boolean actionable,
                               String deregistrationReason,
                               List<ReconciliationItem.RepresentativeChange> changes, List<String> notes,
                               ReconciliationItem.Decision decision, String decisionNote) {}

    public record RunDetailResponse(RunSummary run, List<ItemResponse> items) {}

    public record ApplyRequest(List<String> selectedRecordIds) {}

    @PostMapping("/runs")
    ResponseEntity<?> start() {
        try {
            UUID id = reconcile.startPreview(CurrentActor.require());
            return ResponseEntity.accepted().body(Map.of("id", id));
        } catch (DomainException e) {
            // „Вече тече равнение." — конфликт със състоянието, не грешна заявка.
            return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of("message", e.getMessage()));
        }
    }

    @GetMapping("/runs")
    List<RunSummary> runs() {
        // ponytail: items се зареждат по пускане за actionableCount; отделен count в порта, ако историята стане голяма.
        return reconcile.runs().stream().map(r -> summary(r, reconcile.run(r.id())
                .map(d -> d.items().stream().filter(ReconciliationItem::actionable).count()).orElse(0L))).toList();
    }

    @GetMapping("/runs/{id}")
    ResponseEntity<RunDetailResponse> run(@PathVariable UUID id) {
        return reconcile.run(id).map(d -> ResponseEntity.ok(new RunDetailResponse(
                summary(d.run(), d.items().stream().filter(ReconciliationItem::actionable).count()),
                d.items().stream().map(ReconciliationController::item).toList())))
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @PostMapping("/runs/{id}/apply")
    ResponseEntity<Void> apply(@PathVariable UUID id, @RequestBody ApplyRequest request) {
        if (reconcile.run(id).isEmpty()) {
            return ResponseEntity.notFound().build();
        }
        Set<RegistryIdentifier> selected = request.selectedRecordIds() == null ? Set.of()
                : request.selectedRecordIds().stream().map(RegistryIdentifier::of).collect(Collectors.toSet());
        reconcile.apply(id, selected, CurrentActor.require());
        return ResponseEntity.noContent().build();
    }

    private static RunSummary summary(ReconciliationRun r, long actionable) {
        return new RunSummary(r.id(), r.kind(), r.status(), r.startedBy(), r.startedAt(), r.finishedAt(),
                r.total(), r.processed(), actionable);
    }

    private static ItemResponse item(ReconciliationItem i) {
        return new ItemResponse(i.recordId().toString(), i.subjectName(), i.actionable(),
                i.deregistrationReason().orElse(null), i.changes(), i.notes(), i.decision(), i.decisionNote());
    }
}
