package bg.bulnao.trbg.m10.adapter.out.persistence;

import bg.bulnao.trbg.kernel.Actor;
import bg.bulnao.trbg.kernel.RegistryIdentifier;
import bg.bulnao.trbg.m10.domain.Notification;
import bg.bulnao.trbg.m10.domain.NotificationChannel;
import bg.bulnao.trbg.m10.domain.NotificationPage;
import bg.bulnao.trbg.m10.domain.NotificationStatus;
import bg.bulnao.trbg.m10.domain.NotificationTarget;
import bg.bulnao.trbg.m10.port.out.NotificationRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Component
class NotificationRepositoryAdapter implements NotificationRepository {

    private final NotificationJpaRepository jpaRepository;
    private final NotificationReadJpaRepository readJpaRepository;

    NotificationRepositoryAdapter(NotificationJpaRepository jpaRepository, NotificationReadJpaRepository readJpaRepository) {
        this.jpaRepository = jpaRepository;
        this.readJpaRepository = readJpaRepository;
    }

    @Override
    public void save(Notification notification) {
        UUID registryRecordId = targetOf(notification, NotificationTarget.ForRegistryRecord.class)
                .map(t -> t.registryRecordId().asUuid()).orElse(null);
        String recipientRole = targetOf(notification, NotificationTarget.ForRole.class)
                .map(t -> t.role().name()).orElse(null);

        jpaRepository.save(new NotificationEntity(
                notification.id().asUuid(),
                registryRecordId,
                recipientRole,
                notification.channel().name(),
                notification.recipientAddress().orElse(null),
                notification.templateCode().orElse(null),
                notification.subject(),
                notification.body(),
                notification.sentAt(),
                notification.status().name(),
                notification.failureReason().orElse(null)));
    }

    @SuppressWarnings("unchecked")
    private static <T extends NotificationTarget> Optional<T> targetOf(Notification notification, Class<T> type) {
        return notification.target().filter(type::isInstance).map(t -> (T) t);
    }

    @Override
    public Optional<Notification> findById(RegistryIdentifier id) {
        return jpaRepository.findById(id.asUuid()).map(this::toDomain);
    }

    @Override
    public List<Notification> findByRegistryRecordId(RegistryIdentifier registryRecordId) {
        return jpaRepository.findByRegistryRecordId(registryRecordId.asUuid()).stream().map(this::toDomain).toList();
    }

    @Override
    public List<Notification> findInboxByRegistryRecordIds(List<RegistryIdentifier> registryRecordIds) {
        return jpaRepository.findByRegistryRecordIdInAndChannel(
                        registryRecordIds.stream().map(RegistryIdentifier::asUuid).toList(),
                        NotificationChannel.INTERNAL_INBOX.name())
                .stream().map(this::toDomain).toList();
    }

    @Override
    public List<Notification> findByRole(Actor.Role role) {
        return jpaRepository.findByRecipientRole(role.name()).stream().map(this::toDomain).toList();
    }

    @Override
    public List<Notification> findWithoutTarget() {
        return jpaRepository.findInboxWithoutTarget().stream().map(this::toDomain).toList();
    }

    @Override
    public long countUnreadForInbox(UUID accountId, Actor.Role role, List<RegistryIdentifier> accessibleRecordIds) {
        long count = jpaRepository.countUnreadWithoutTarget(accountId)
                + jpaRepository.countUnreadByRecipientRole(accountId, role.name());
        if (!accessibleRecordIds.isEmpty()) {
            List<UUID> ids = accessibleRecordIds.stream().map(RegistryIdentifier::asUuid).toList();
            count += jpaRepository.countUnreadByRegistryRecordIds(accountId, ids);
        }
        return count;
    }

    @Override
    public void markRead(RegistryIdentifier notificationId, UUID accountId) {
        var key = new NotificationReadEntity.Key(notificationId.asUuid(), accountId);
        if (!readJpaRepository.existsById(key)) {
            readJpaRepository.save(new NotificationReadEntity(notificationId.asUuid(), accountId, Instant.now()));
        }
    }

    @Override
    public Set<RegistryIdentifier> findReadNotificationIds(UUID accountId, List<RegistryIdentifier> notificationIds) {
        List<UUID> ids = notificationIds.stream().map(RegistryIdentifier::asUuid).toList();
        return readJpaRepository.findByAccountIdAndNotificationIdIn(accountId, ids).stream()
                .map(r -> RegistryIdentifier.of(r.getNotificationId()))
                .collect(Collectors.toSet());
    }

    @Override
    public NotificationPage findEmails(Optional<NotificationStatus> status, int page, int size) {
        Pageable pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "sentAt"));
        String channel = NotificationChannel.EMAIL.name();
        Page<NotificationEntity> result = status
                .map(s -> jpaRepository.findByChannelAndStatus(channel, s.name(), pageable))
                .orElseGet(() -> jpaRepository.findByChannel(channel, pageable));
        return new NotificationPage(result.getContent().stream().map(this::toDomain).toList(),
                result.getTotalElements(), page, size);
    }

    private Notification toDomain(NotificationEntity e) {
        // .parse(...), не .valueOf(...) — read path върху персистирани данни, виж CLAUDE.md
        // (известен инцидент: премахнато/преименувано enum име чупи целия read вместо
        // само засегнатия ред).
        Optional<NotificationTarget> target = e.getRegistryRecordId() != null
                ? Optional.of(new NotificationTarget.ForRegistryRecord(RegistryIdentifier.of(e.getRegistryRecordId())))
                : e.getRecipientRole() != null
                        ? Optional.of(new NotificationTarget.ForRole(Actor.Role.parse(e.getRecipientRole())))
                        : Optional.empty();
        return new Notification(
                RegistryIdentifier.of(e.getId()),
                target,
                NotificationChannel.parse(e.getChannel()),
                Optional.ofNullable(e.getRecipientAddress()),
                Optional.ofNullable(e.getTemplateCode()),
                e.getSubject(), e.getBody(), e.getSentAt(),
                NotificationStatus.parse(e.getStatus()),
                Optional.ofNullable(e.getFailureReason()));
    }
}
