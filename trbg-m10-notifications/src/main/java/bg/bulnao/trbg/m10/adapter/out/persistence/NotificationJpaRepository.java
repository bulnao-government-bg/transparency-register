package bg.bulnao.trbg.m10.adapter.out.persistence;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

interface NotificationJpaRepository extends JpaRepository<NotificationEntity, UUID> {

    List<NotificationEntity> findByRegistryRecordId(UUID registryRecordId);

    List<NotificationEntity> findByRegistryRecordIdInAndChannel(Collection<UUID> registryRecordIds, String channel);

    List<NotificationEntity> findByRecipientRole(String recipientRole);

    Page<NotificationEntity> findByChannel(String channel, Pageable pageable);

    Page<NotificationEntity> findByChannelAndStatus(String channel, String status, Pageable pageable);

    /** Известия без изрична цел — видими за всеки логнат потребител. Само INTERNAL_INBOX:
     * EMAIL без цел (напр. отказ на заявка за INSTITUTION_ADMIN) са адресирани до един
     * конкретен човек и съдържат лични данни — не бива да се показват в чужди inbox-и. */
    @Query("""
            SELECT n FROM NotificationEntity n
            WHERE n.registryRecordId IS NULL AND n.recipientRole IS NULL
              AND n.channel = 'INTERNAL_INBOX'
            """)
    List<NotificationEntity> findInboxWithoutTarget();

    // --- Броячи за баджа в навигацията (без хидратиране на цели известия). Трите
    //     предиката са взаимно изключващи се (виж NotificationEntity: точно едно от
    //     registryRecordId/recipientRole е зададено, targetless = нито едно), затова
    //     сборът им не брои двойно. --------------------------------------------------

    @Query("""
            SELECT count(n) FROM NotificationEntity n
            WHERE n.registryRecordId IS NULL AND n.recipientRole IS NULL
              AND n.channel = 'INTERNAL_INBOX'
              AND NOT EXISTS (SELECT r FROM NotificationReadEntity r
                              WHERE r.notificationId = n.id AND r.accountId = :accountId)
            """)
    long countUnreadWithoutTarget(@Param("accountId") UUID accountId);

    @Query("""
            SELECT count(n) FROM NotificationEntity n
            WHERE n.recipientRole = :role
              AND NOT EXISTS (SELECT r FROM NotificationReadEntity r
                              WHERE r.notificationId = n.id AND r.accountId = :accountId)
            """)
    long countUnreadByRecipientRole(@Param("accountId") UUID accountId, @Param("role") String role);

    /** Само вътрешната кутия: е-писмата по партидата са копия на същите събития. */
    @Query("""
            SELECT count(n) FROM NotificationEntity n
            WHERE n.registryRecordId IN :recordIds
              AND n.channel = 'INTERNAL_INBOX'
              AND NOT EXISTS (SELECT r FROM NotificationReadEntity r
                              WHERE r.notificationId = n.id AND r.accountId = :accountId)
            """)
    long countUnreadByRegistryRecordIds(@Param("accountId") UUID accountId,
                                        @Param("recordIds") Collection<UUID> recordIds);
}
