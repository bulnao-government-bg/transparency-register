package bg.bulnao.trbg.kernel;

import java.time.Instant;
import java.util.UUID;

/**
 * Базов маркер за домейн събития, публикувани от агрегатите на всеки модул.
 * Всяко събитие носи достатъчно метаданни, за да стане журнален запис
 * (chl. 12 НОИИСРЕАУ) без допълнителна информация от извикващия.
 */
public interface DomainEvent {

    UUID eventId();

    RegistryIdentifier aggregateId();

    Instant occurredAt();

    Actor actor();

    /** Кратко машинно име на събитието, напр. "RegistryRecordRegistered" — за журнала и проекциите. */
    String eventType();
}
