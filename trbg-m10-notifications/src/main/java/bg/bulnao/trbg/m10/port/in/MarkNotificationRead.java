package bg.bulnao.trbg.m10.port.in;

import bg.bulnao.trbg.kernel.RegistryIdentifier;

import java.util.UUID;

/** Отбелязва известие като прочетено от конкретен акаунт (per-акаунт read state — виж
 * {@code NotificationTarget} javadoc за защо известието не принадлежи на един акаунт).
 * Собствеността се проверява от извикващия ({@code NotificationController}), НЕ тук —
 * виж javadoc-а на контролера за защо (кръгова bean зависимост през
 * RegistryRecordAccessPort/RegistryRecordService/NotificationService). */
public interface MarkNotificationRead {

    void markRead(RegistryIdentifier notificationId, UUID accountId);
}
