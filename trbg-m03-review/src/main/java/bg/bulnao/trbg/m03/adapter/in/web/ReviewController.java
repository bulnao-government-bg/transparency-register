package bg.bulnao.trbg.m03.adapter.in.web;

import bg.bulnao.trbg.kernel.RegistryIdentifier;
import bg.bulnao.trbg.m01.port.in.CompleteRegistration;
import bg.bulnao.trbg.m01.port.in.DeregisterRegistryRecord;
import bg.bulnao.trbg.m01.port.in.FindRegistryRecord;
import bg.bulnao.trbg.m01.port.in.ReviewSubmission;
import bg.bulnao.trbg.m02.port.in.ReviewDeregistrationRequests;
import bg.bulnao.trbg.m03.domain.ReviewQueueItem;
import bg.bulnao.trbg.m03.port.in.EnforceCorrectionDeadlines;
import bg.bulnao.trbg.m03.port.in.ListReviewQueue;
import bg.bulnao.trbg.m08.adapter.in.security.CurrentActor;
import bg.bulnao.trbg.m10.domain.NotificationChannel;
import bg.bulnao.trbg.m10.domain.NotificationTarget;
import bg.bulnao.trbg.m10.port.in.SendNotification;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Работно място на длъжностното лице по чл. 3 от Наредбата. Действията по
 * одобрение/указания/служебно заличаване не създават нова логика тук — викат
 * директно съответните входни портове на М01, вече журнализирани от там.
 * Указанията за отстраняване на нередовности допълнително известяват РИ през
 * М10 (чл. 7, ал. 2 от Наредбата: вътрешната пощенска кутия е основният канал).
 */
@RestController
@RequestMapping("/api/v1")
class ReviewController {

    private final ListReviewQueue listReviewQueue;
    private final EnforceCorrectionDeadlines enforceCorrectionDeadlines;
    private final ReviewSubmission reviewSubmission;
    private final CompleteRegistration completeRegistration;
    private final DeregisterRegistryRecord deregisterRegistryRecord;
    private final FindRegistryRecord findRegistryRecord;
    private final SendNotification sendNotification;
    private final ReviewDeregistrationRequests deregistrationRequests;

    ReviewController(ListReviewQueue listReviewQueue,
                      EnforceCorrectionDeadlines enforceCorrectionDeadlines,
                      ReviewSubmission reviewSubmission,
                      CompleteRegistration completeRegistration,
                      DeregisterRegistryRecord deregisterRegistryRecord,
                      FindRegistryRecord findRegistryRecord,
                      SendNotification sendNotification,
                      ReviewDeregistrationRequests deregistrationRequests) {
        this.deregistrationRequests = deregistrationRequests;
        this.listReviewQueue = listReviewQueue;
        this.enforceCorrectionDeadlines = enforceCorrectionDeadlines;
        this.reviewSubmission = reviewSubmission;
        this.completeRegistration = completeRegistration;
        this.deregisterRegistryRecord = deregisterRegistryRecord;
        this.findRegistryRecord = findRegistryRecord;
        this.sendNotification = sendNotification;
    }

    @GetMapping("/review-queue")
    ReviewQueueResponse queue() {
        Instant now = Instant.now();
        List<ItemView> awaitingReview = listReviewQueue.listAwaitingReview().stream()
                .map(item -> ItemView.of(item, now)).toList();
        List<ItemView> awaitingCorrections = listReviewQueue.listAwaitingCorrections().stream()
                .map(item -> ItemView.of(item, now)).toList();
        return new ReviewQueueResponse(awaitingReview, awaitingCorrections, deregistrationRequests.listOpen());
    }

    // --- Заявления за заличаване по чл. 16, ал. 1 ЗППИ (М02, docs/deregistration.md) ---

    @PostMapping("/review-queue/deregistration-requests/{requestId}/approve")
    ResponseEntity<Void> approveDeregistration(@PathVariable String requestId) {
        deregistrationRequests.approve(RegistryIdentifier.of(requestId), CurrentActor.require());
        return ResponseEntity.ok().build();
    }

    @PostMapping("/review-queue/deregistration-requests/{requestId}/request-corrections")
    ResponseEntity<Void> requestDeregistrationCorrections(@PathVariable String requestId,
                                                          @RequestBody RequestCorrectionsRequest request) {
        deregistrationRequests.requestCorrections(RegistryIdentifier.of(requestId), request.instructions(),
                CurrentActor.require());
        return ResponseEntity.ok().build();
    }

    @GetMapping("/review-queue/deregistration-requests/{requestId}/documents")
    List<DocumentView> deregistrationDocuments(@PathVariable String requestId) {
        return deregistrationRequests.documents(RegistryIdentifier.of(requestId)).stream()
                .map(d -> new DocumentView(d.id(), d.kind().name(), d.label(), d.signatureValid(), d.failureReason()))
                .toList();
    }

    @GetMapping("/review-queue/deregistration-requests/{requestId}/documents/{documentId}")
    ResponseEntity<byte[]> deregistrationDocument(@PathVariable String requestId, @PathVariable String documentId) {
        return deregistrationRequests.download(RegistryIdentifier.of(requestId), documentId)
                .map(bytes -> ResponseEntity.ok().contentType(MediaType.APPLICATION_PDF)
                        .header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename=\"document.pdf\"").body(bytes))
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @PostMapping("/registry-records/{registryRecordId}/approve")
    ResponseEntity<Void> approve(@PathVariable String registryRecordId) {
        completeRegistration.register(RegistryIdentifier.of(registryRecordId), CurrentActor.require());
        return ResponseEntity.ok().build();
    }

    @PostMapping("/registry-records/{registryRecordId}/request-corrections")
    ResponseEntity<Void> requestCorrections(@PathVariable String registryRecordId,
                                             @RequestBody RequestCorrectionsRequest request) {
        RegistryIdentifier id = RegistryIdentifier.of(registryRecordId);
        reviewSubmission.requestCorrections(id, request.instructions(), CurrentActor.require());
        notifyCorrectionsRequested(id, request.instructions());
        return ResponseEntity.ok().build();
    }

    /**
     * Уведомява РИ за указанията (чл. 7, ал. 2 от Наредбата) — вътрешната пощенска
     * кутия винаги получава съобщението; е-поща е допълнителен канал, ако партидата
     * има деклариран адрес. Провал на е-пощата (М10 — деградирал режим) не пречи на
     * вече завършеното действие в М01 — затова е ЕТО тук, след успешния requestCorrections.
     */
    private void notifyCorrectionsRequested(RegistryIdentifier registryRecordId, String instructions) {
        Map<String, String> params = Map.of("instructions", instructions == null ? "" : instructions);
        Optional<NotificationTarget> target = Optional.of(new NotificationTarget.ForRegistryRecord(registryRecordId));
        sendNotification.sendUsingTemplate(target, NotificationChannel.INTERNAL_INBOX,
                Optional.empty(), CORRECTIONS_TEMPLATE, params, CurrentActor.require());

        findRegistryRecord.findById(registryRecordId)
                .map(record -> record.particulars().email())
                .filter(email -> email != null && !email.isBlank())
                .ifPresent(email -> sendNotification.sendUsingTemplate(target, NotificationChannel.EMAIL,
                        Optional.of(email), CORRECTIONS_TEMPLATE, params, CurrentActor.require()));
    }

    /** Шаблон в М10 (V49) — текстът се редактира от ADMINISTRATOR в „Шаблони". */
    private static final String CORRECTIONS_TEMPLATE = "CORRECTIONS_REQUESTED";

    @PostMapping("/registry-records/{registryRecordId}/deregister-officially")
    ResponseEntity<Void> deregisterOfficially(@PathVariable String registryRecordId,
                                               @RequestBody DeregisterRequest request) {
        deregisterRegistryRecord.deregisterOfficially(
                RegistryIdentifier.of(registryRecordId), request.reason(), CurrentActor.require());
        return ResponseEntity.ok().build();
    }

    @PostMapping("/review-queue/enforce-deadlines")
    EnforceResponse enforceDeadlines() {
        int deleted = enforceCorrectionDeadlines.enforce(CurrentActor.require());
        var deregistration = deregistrationRequests.enforceDeadlines(CurrentActor.require(), false);
        return new EnforceResponse(deleted, deregistration.expired());
    }

    record RequestCorrectionsRequest(String instructions) {
    }

    record DeregisterRequest(String reason) {
    }

    /** {@code expiredDeregistrationRequests} — отпаднали заявления за заличаване (изтекли указания). */
    record EnforceResponse(int deletedCount, int expiredDeregistrationRequests) {
    }

    record ReviewQueueResponse(List<ItemView> awaitingReview, List<ItemView> awaitingCorrections,
                               List<ReviewDeregistrationRequests.QueueItem> deregistrationRequests) {
    }

    record DocumentView(String id, String kind, String label, Boolean signatureValid, String failureReason) {
    }

    record ItemView(String registryRecordId, String entryType, String name, String status,
                     Instant statusSince, Instant deadline, boolean overdue) {
        static ItemView of(ReviewQueueItem item, Instant now) {
            return new ItemView(item.registryRecordId().toString(), item.entryType().name(), item.name(),
                    item.status().name(), item.statusSince(), item.deadline(), item.isOverdue(now));
        }
    }
}
