package bg.bulnao.trbg.m12.domain;

import bg.bulnao.trbg.kernel.Actor;
import bg.bulnao.trbg.kernel.DomainEvent;
import bg.bulnao.trbg.kernel.QualifiedTimestamp;
import bg.bulnao.trbg.kernel.RegistryIdentifier;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Objects;
import java.util.UUID;

/**
 * Неизменяем журнален запис по чл. 12, ал. 1–5 НОИИСРЕАУ.
 *
 * <p>Записите се създават еднократно (append-only) и никога не се променят или
 * изтриват след създаване — гаранцията се налага на ниво база данни
 * (виж V1__m12_journal_core.sql: BEFORE UPDATE/DELETE тригер) и на ниво API
 * (портовете в trbg-m12-journal не предлагат операции за промяна).
 *
 * <p>{@code previousHash}/{@code hash} образуват хеш-верига (SHA-256) върху
 * целия журнал на дадена партида/агрегат за криптографска защита на интегритета.
 */
public final class JournalRecord {

    private final UUID id;
    private final RegistryIdentifier aggregateId;
    private final String eventType;
    private final String payloadJson;
    private final Actor actor;
    private final Instant occurredAt;
    private final QualifiedTimestamp qualifiedTimestamp;
    private final String previousHash;
    private final String hash;
    private final String actorSeal;

    private JournalRecord(UUID id, RegistryIdentifier aggregateId, String eventType,
                           String payloadJson, Actor actor, Instant occurredAt,
                           QualifiedTimestamp qualifiedTimestamp, String previousHash, String hash, String actorSeal) {
        this.id = Objects.requireNonNull(id, "id");
        this.aggregateId = Objects.requireNonNull(aggregateId, "aggregateId");
        this.eventType = Objects.requireNonNull(eventType, "eventType");
        this.payloadJson = Objects.requireNonNull(payloadJson, "payloadJson");
        this.actor = Objects.requireNonNull(actor, "actor");
        this.occurredAt = Objects.requireNonNull(occurredAt, "occurredAt");
        this.qualifiedTimestamp = Objects.requireNonNull(qualifiedTimestamp, "qualifiedTimestamp");
        this.previousHash = previousHash; // null допустимо само за първия запис на агрегата
        this.hash = Objects.requireNonNull(hash, "hash");
        this.actorSeal = Objects.requireNonNull(actorSeal, "actorSeal");
    }

    /**
     * Създава нов журнален запис за дадено домейн събитие, свързвайки го в хеш-веригата
     * на агрегата чрез {@code previousHash}. Извиква се единствено от
     * {@code JournalService} (application слой) — не e публично API за модулите.
     */
    public static JournalRecord create(DomainEvent event, String payloadJson,
                                        QualifiedTimestamp qualifiedTimestamp, String previousHash) {
        // TIMESTAMPTZ пази микросекунди: хешира се точно стойността, която ще бъде прочетена обратно.
        QualifiedTimestamp sealed = new QualifiedTimestamp(
                qualifiedTimestamp.timestamp().truncatedTo(ChronoUnit.MICROS),
                qualifiedTimestamp.issuer(), qualifiedTimestamp.tokenRfc3161());
        Instant occurredAt = event.occurredAt().truncatedTo(ChronoUnit.MICROS);
        String actorSeal = actorSeal(event.actor());
        String hash = HashChain.computeHash(previousHash, event.aggregateId().toString(),
                event.eventType(), actorSeal, occurredAt, payloadJson, sealed.timestamp());
        return new JournalRecord(event.eventId(), event.aggregateId(), event.eventType(),
                payloadJson, event.actor(), occurredAt, sealed, previousHash, hash, actorSeal);
    }

    /** Реконструкция от съхранено състояние (адаптера за четене) — не преизчислява хеша. */
    public static JournalRecord restore(UUID id, RegistryIdentifier aggregateId, String eventType,
                                         String payloadJson, Actor actor, Instant occurredAt,
                                         QualifiedTimestamp qualifiedTimestamp,
                                         String previousHash, String hash) {
        return restore(id, aggregateId, eventType, payloadJson, actor, occurredAt, qualifiedTimestamp,
                previousHash, hash, actorSeal(actor));
    }

    /** С извършителя, както е записан: премахната по-късно роля се чете като UNKNOWN и иначе би развалила хеша. */
    public static JournalRecord restore(UUID id, RegistryIdentifier aggregateId, String eventType,
                                         String payloadJson, Actor actor, Instant occurredAt,
                                         QualifiedTimestamp qualifiedTimestamp,
                                         String previousHash, String hash, String actorSeal) {
        return new JournalRecord(id, aggregateId, eventType, payloadJson, actor, occurredAt,
                qualifiedTimestamp, previousHash, hash, actorSeal);
    }

    public static String actorSeal(String type, String role, String identifier) {
        return type + '|' + role + '|' + identifier;
    }

    /** Същите три стойности, които адаптерът записва в actor_type, actor_role и actor_identifier. */
    private static String actorSeal(Actor actor) {
        return switch (actor) {
            case Actor.Person p -> actorSeal("PERSON", p.role().name(), p.identifier());
            case Actor.AutomatedSystem s -> actorSeal("SYSTEM", null, s.name());
            case Actor.InstitutionSystem i -> actorSeal("SYSTEM", "INSTITUTION_SYSTEM", i.authorityBodyCode());
        };
    }

    /**
     * Отговаря ли хешът на съдържанието на записа. Записите отпреди 2026-12-05 са хеширани с
     * наносекунден печат, а базата го е закръглила до микросекунда — те не могат да се пренапишат,
     * затова при несъответствие се търси изгубеният остатък (-500..499 ns). Преместване на
     * съхранения печат с 1 µs или повече и всяка друга промяна остават откриваеми.
     */
    // ponytail: до 1000 SHA-256 на стар (или подменен) запис. Ако "Провери целостта" стане
    // бавна: преизползвайте MessageDigest за общия префикс (clone).
    public boolean isHashIntact() {
        Instant stored = qualifiedTimestamp.timestamp();
        if (HashChain.computeHash(previousHash, aggregateId.toString(), eventType, actorSeal, occurredAt,
                payloadJson, stored).equals(hash)) {
            return true;
        }
        // Запис отпреди 2026-12-22: хешът му не обхваща извършителя и occurred_at.
        if (hashAt(stored).equals(hash)) {
            return true;
        }
        for (int nanos = -500; nanos < 500; nanos++) {
            if (hashAt(stored.plusNanos(nanos)).equals(hash)) {
                return true;
            }
        }
        return false;
    }

    private String hashAt(Instant timestamp) {
        return HashChain.computeHash(previousHash, aggregateId.toString(), eventType, payloadJson, timestamp);
    }

    public UUID id() { return id; }
    public RegistryIdentifier aggregateId() { return aggregateId; }
    public String eventType() { return eventType; }
    public String payloadJson() { return payloadJson; }
    public Actor actor() { return actor; }
    public Instant occurredAt() { return occurredAt; }
    public QualifiedTimestamp qualifiedTimestamp() { return qualifiedTimestamp; }
    public String previousHash() { return previousHash; }
    public String hash() { return hash; }
}
