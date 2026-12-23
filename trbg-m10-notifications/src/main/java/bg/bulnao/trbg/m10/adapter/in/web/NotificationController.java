package bg.bulnao.trbg.m10.adapter.in.web;

import bg.bulnao.trbg.kernel.DomainException;
import bg.bulnao.trbg.kernel.RegistryIdentifier;
import bg.bulnao.trbg.m08.adapter.in.security.CurrentActor;
import bg.bulnao.trbg.m10.domain.Notification;
import bg.bulnao.trbg.m10.domain.NotificationChannel;
import bg.bulnao.trbg.m10.domain.NotificationPage;
import bg.bulnao.trbg.m10.domain.NotificationStatus;
import bg.bulnao.trbg.m10.domain.NotificationTarget;
import bg.bulnao.trbg.m10.port.in.FindNotifications;
import bg.bulnao.trbg.m10.port.in.MarkNotificationRead;
import bg.bulnao.trbg.m10.port.in.SendNotification;
import bg.bulnao.trbg.m10.port.out.RegistryRecordAccessPort;
import org.springframework.web.bind.annotation.*;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * REST адаптер за М10. {@code /by-registry-record/**} и {@code /*\/read} са достъпни за всеки
 * логнат потребител ({@code SecurityConfig}) — собствеността/видимостта се проверява ТУК
 * (през {@link RegistryRecordAccessPort}, реализиран в trbg-app — виж javadoc-а на порта за
 * защо не е директна М01 зависимост), огледално на {@code DeclarationController}/
 * {@code SelfServiceCertificateController}, не чрез ролеви списък. Останалото
 * ({@code /work-queue}, изпращане, шаблони) си остава само за вътрешните роли.
 */
@RestController
@RequestMapping("/api/v1/notifications")
class NotificationController {

    private final SendNotification sendNotification;
    private final FindNotifications findNotifications;
    private final MarkNotificationRead markNotificationRead;
    private final RegistryRecordAccessPort accessPort;

    NotificationController(SendNotification sendNotification, FindNotifications findNotifications,
                            MarkNotificationRead markNotificationRead, RegistryRecordAccessPort accessPort) {
        this.sendNotification = sendNotification;
        this.findNotifications = findNotifications;
        this.markNotificationRead = markNotificationRead;
        this.accessPort = accessPort;
    }

    @PostMapping
    NotificationResponse send(@RequestBody SendNotificationRequest request) {
        Optional<NotificationTarget> target = request.registryRecordId() == null ? Optional.empty()
                : Optional.of(new NotificationTarget.ForRegistryRecord(RegistryIdentifier.of(request.registryRecordId())));
        Notification notification = request.templateCode() != null
                ? sendNotification.sendUsingTemplate(
                        target, NotificationChannel.valueOf(request.channel()), Optional.ofNullable(request.recipientAddress()),
                        request.templateCode(), request.params() == null ? Map.of() : request.params(), CurrentActor.require())
                : sendNotification.sendRaw(
                        target, NotificationChannel.valueOf(request.channel()), Optional.ofNullable(request.recipientAddress()),
                        request.subject(), request.body(), CurrentActor.require());
        return NotificationResponse.of(notification, false);
    }

    /** Достъпно за всеки логнат потребител с достъп до партидата (self-service — виж класовия
     * javadoc), не само вътрешните роли. Външните виждат само вътрешната кутия — е-писмата са копия
     * на същите събития; служителите виждат и тях със статуса им. Адрес на получателя не се връща
     * на никого (за адресите е „Изходящи е-писма“, само ADMINISTRATOR). */
    @GetMapping("/by-registry-record/{registryRecordId}")
    List<NotificationResponse> inbox(@PathVariable String registryRecordId) {
        RegistryIdentifier id = RegistryIdentifier.of(registryRecordId);
        // Служебните роли четат кореспонденцията на всяка партида (back-office RegistryRecordDetailPage) —
        // огледално на RegistryRecordController#requireAccess.
        var role = CurrentActor.require().role();
        boolean internal = role == bg.bulnao.trbg.kernel.Actor.Role.AUDIT_OFFICE_OFFICIAL
                || role == bg.bulnao.trbg.kernel.Actor.Role.ADMINISTRATOR;
        if (!internal && !accessPort.isAccessibleBy(id, CurrentActor.currentAccountId(), CurrentActor.currentPersonIdentifier())) {
            throw new DomainException("Нямате права върху тази партида.");
        }
        List<Notification> visible = findNotifications.findByRegistryRecordId(id).stream()
                .filter(n -> internal || n.channel() == NotificationChannel.INTERNAL_INBOX)
                .toList();
        return withReadState(visible).stream().map(NotificationController::withoutRecipientAddress).toList();
    }

    /** Цялата вътрешна кутия на текущия потребител с една заявка — по всички достъпни партиди и без изрична
     * цел (същите партиди като баджа в {@link #unreadCount}). */
    @GetMapping("/inbox")
    List<NotificationResponse> myInbox() {
        List<Notification> all = new ArrayList<>(findNotifications.findInboxByRegistryRecordIds(accessPort
                .accessibleRecordIds(CurrentActor.currentAccountId(), CurrentActor.currentPersonIdentifier())));
        all.addAll(findNotifications.findWithoutTarget());
        return withReadState(all).stream().map(NotificationController::withoutRecipientAddress).toList();
    }

    /** Брой непрочетени съобщения за текущия потребител — за баджа в навигацията. Брои трите
     * взаимно изключващи се източника, които inbox-ите реално показват: известия без изрична
     * цел (видими за всеки), служебната опашка по неговата роля (back-office,
     * {@code NotificationsPage}) и известията по партидите му (public, {@code InboxPage}).
     * Достъпно за всеки логнат потребител (SecurityConfig); филтрацията по актьор е тук.
     * Самоличността се подава като {@code currentPersonIdentifier()} — същото както в
     * {@link #inbox} и {@code RegistryRecordController#findMine}, за да не се разминат баджът
     * и списъкът за seed/служебни акаунти (виж {@code UserAccount} javadoc: {@code username}
     * и {@code personIdentifier} може да се различават). */
    @GetMapping("/unread-count")
    Map<String, Long> unreadCount() {
        var actor = CurrentActor.require();
        UUID accountId = CurrentActor.currentAccountId();
        List<RegistryIdentifier> recordIds = accessPort.accessibleRecordIds(
                accountId, CurrentActor.currentPersonIdentifier());
        return Map.of("count", findNotifications.countUnreadForInbox(accountId, actor.role(), recordIds));
    }

    /** Известия без изрична цел — видими за всеки логнат потребител, затова се добавят и в
     * public, и в back-office inbox-а (огледално на брояча {@code /unread-count}).
     * {@code recipientAddress} се маха — този ендпойнт е видим за целия логнат потребителски
     * кръг, а адресът на доставка е излишен за inbox изгледа и е PII. */
    @GetMapping("/without-target")
    List<NotificationResponse> withoutTarget() {
        return withReadState(findNotifications.findWithoutTarget()).stream()
                .map(NotificationController::withoutRecipientAddress)
                .toList();
    }

    private static NotificationResponse withoutRecipientAddress(NotificationResponse r) {
        return new NotificationResponse(r.id(), r.registryRecordId(), r.channel(), null, r.templateCode(),
                r.subject(), r.body(), r.sentAt(), r.status(), r.failureReason(), r.read());
    }

    /** „Изходящи е-писма" — всички EMAIL уведомления с адрес и статус (PENDING/SENT/FAILED),
     * най-новите първи. Само ADMINISTRATOR (SecurityConfig) — съдържа лични данни. */
    @GetMapping("/emails")
    EmailPageResponse emails(@RequestParam(required = false) String status,
                             @RequestParam(defaultValue = "0") int page,
                             @RequestParam(defaultValue = "50") int size) {
        Optional<NotificationStatus> filter = status == null || status.isBlank()
                ? Optional.empty() : Optional.of(NotificationStatus.parse(status));
        NotificationPage result = findNotifications.findEmails(filter, page, size);
        return new EmailPageResponse(result.items().stream().map(n -> NotificationResponse.of(n, false)).toList(),
                result.totalCount(), result.page(), result.size());
    }

    record EmailPageResponse(List<NotificationResponse> items, long totalCount, int page, int size) {
    }

    /** Служебната опашка за известия по роля (напр. "нова партида очаква преглед") — само
     * вътрешните роли, виж SecurityConfig. */
    @GetMapping("/work-queue")
    List<NotificationResponse> workQueue() {
        return withReadState(findNotifications.findByRole(CurrentActor.require().role()));
    }

    /** Собствеността се проверява ТУК (не в NotificationService) — да сложим
     * {@link RegistryRecordAccessPort} като зависимост на NotificationService би затворило
     * кръгова bean зависимост (RegistryRecordAccessAdapter → RegistryRecordService →
     * NotificationService → RegistryRecordAccessPort → RegistryRecordAccessAdapter; виж
     * javadoc-а на RegistryRecordAccessAdapter и hotfix от 2026-09-08). Контролерът е
     * безопасно място — никой не зависи ОТ него. */
    @PostMapping("/{notificationId}/read")
    void markRead(@PathVariable String notificationId) {
        RegistryIdentifier id = RegistryIdentifier.of(notificationId);
        Notification notification = findNotifications.findById(id)
                .orElseThrow(() -> new DomainException("Няма известие с идентификатор " + id));
        var actor = CurrentActor.require();
        if (!isVisibleTo(notification, actor)) {
            throw new DomainException("Нямате права върху това известие.");
        }
        markNotificationRead.markRead(id, CurrentActor.currentAccountId());
    }

    /** Известие без изрична цел (нито ForRegistryRecord, нито ForRole) е видимо за всеки
     * логнат потребител само в канал INTERNAL_INBOX — огледално на {@code findWithoutTarget}
     * (EMAIL без цел са лични и не се показват в чужди inbox-и). Самоличността
     * за проверката по партида е {@code currentPersonIdentifier()} (не {@code username}) —
     * същото както в {@link #inbox}. */
    private boolean isVisibleTo(Notification notification, bg.bulnao.trbg.kernel.Actor.Person actor) {
        return notification.target()
                .map(target -> switch (target) {
                    case NotificationTarget.ForRegistryRecord forRecord ->
                            accessPort.isAccessibleBy(forRecord.registryRecordId(), CurrentActor.currentAccountId(),
                                    CurrentActor.currentPersonIdentifier());
                    case NotificationTarget.ForRole forRole -> forRole.role() == actor.role();
                })
                .orElse(notification.channel() == NotificationChannel.INTERNAL_INBOX);
    }

    private List<NotificationResponse> withReadState(List<Notification> notifications) {
        UUID accountId = CurrentActor.currentAccountId();
        List<RegistryIdentifier> ids = notifications.stream().map(Notification::id).toList();
        Set<RegistryIdentifier> readIds = findNotifications.findReadNotificationIds(accountId, ids);
        return notifications.stream().map(n -> NotificationResponse.of(n, readIds.contains(n.id()))).toList();
    }

    record SendNotificationRequest(String registryRecordId, String channel, String recipientAddress,
                                    String templateCode, Map<String, String> params, String subject, String body) {
    }

    record NotificationResponse(String id, String registryRecordId, String channel, String recipientAddress,
                                 String templateCode, String subject, String body, java.time.Instant sentAt,
                                 String status, String failureReason, boolean read) {
        static NotificationResponse of(Notification n, boolean read) {
            return new NotificationResponse(n.id().toString(), n.registryRecordId().map(Object::toString).orElse(null),
                    n.channel().name(), n.recipientAddress().orElse(null), n.templateCode().orElse(null),
                    n.subject(), n.body(), n.sentAt(), n.status().name(), n.failureReason().orElse(null), read);
        }
    }
}
