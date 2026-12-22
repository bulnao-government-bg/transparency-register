package bg.bulnao.trbg.m02.domain;

import bg.bulnao.trbg.kernel.DomainException;
import bg.bulnao.trbg.kernel.LegalDeadline;
import bg.bulnao.trbg.kernel.RegistryIdentifier;

import java.time.Instant;
import java.util.EnumSet;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * Заявление за заличаване на вписването по чл. 16, ал. 1 ЗППИ / чл. 8, ал. 1 от Наредбата.
 * „В процес на проверка" и „указания" са статуси на ЗАЯВЛЕНИЕТО — партидата остава
 * {@code REGISTERED}, докато не бъде заличена (docs/deregistration.md, решение 6).
 */
public final class DeregistrationRequest {

    public enum Status {
        DRAFT, UNDER_REVIEW, CORRECTIONS_REQUESTED, COMPLETED, WITHDRAWN, EXPIRED;

        public static final Set<Status> OPEN = EnumSet.of(DRAFT, UNDER_REVIEW, CORRECTIONS_REQUESTED);
    }

    private final RegistryIdentifier id;
    private final RegistryIdentifier registryRecordId;
    private final Instant createdAt;
    private Status status;
    private Instant statusSince;
    private DeclarantCapacity capacity; // nullable до подаване
    private String reviewNote; // защо е при длъжностно лице
    private String instructions; // последните указания
    private Instant escalatedAt; // ескалация при просрочие от длъжностното лице

    private DeregistrationRequest(RegistryIdentifier id, RegistryIdentifier registryRecordId, Instant createdAt) {
        this.id = Objects.requireNonNull(id);
        this.registryRecordId = Objects.requireNonNull(registryRecordId);
        this.createdAt = Objects.requireNonNull(createdAt);
    }

    public static DeregistrationRequest start(RegistryIdentifier registryRecordId) {
        DeregistrationRequest r = new DeregistrationRequest(RegistryIdentifier.generate(), registryRecordId, Instant.now());
        r.status = Status.DRAFT;
        r.statusSince = r.createdAt;
        return r;
    }

    public static DeregistrationRequest restore(RegistryIdentifier id, RegistryIdentifier registryRecordId,
                                                Instant createdAt, Status status, Instant statusSince,
                                                DeclarantCapacity capacity, String reviewNote, String instructions,
                                                Instant escalatedAt) {
        DeregistrationRequest r = new DeregistrationRequest(id, registryRecordId, createdAt);
        r.status = status;
        r.statusSince = statusSince;
        r.capacity = capacity;
        r.reviewNote = reviewNote;
        r.instructions = instructions;
        r.escalatedAt = escalatedAt;
        return r;
    }

    /** Подаване (и повторно подаване след указания) — капацитетът се фиксира при всяко подаване. */
    public void submitted(DeclarantCapacity capacity) {
        requireStatus(Status.DRAFT, Status.CORRECTIONS_REQUESTED);
        this.capacity = Objects.requireNonNull(capacity);
    }

    public void toReview(String note) {
        requireStatus(Status.DRAFT, Status.CORRECTIONS_REQUESTED);
        this.reviewNote = note;
        this.escalatedAt = null;
        moveTo(Status.UNDER_REVIEW);
    }

    public void requestCorrections(String instructions) {
        requireStatus(Status.UNDER_REVIEW);
        if (instructions == null || instructions.isBlank()) {
            throw new DomainException("Въведете указания за отстраняване на нередовностите.");
        }
        this.instructions = instructions.trim();
        moveTo(Status.CORRECTIONS_REQUESTED);
    }

    public void complete() {
        requireStatus(Status.DRAFT, Status.UNDER_REVIEW, Status.CORRECTIONS_REQUESTED);
        moveTo(Status.COMPLETED);
    }

    public void withdraw() {
        requireStatus(Status.DRAFT, Status.UNDER_REVIEW, Status.CORRECTIONS_REQUESTED);
        moveTo(Status.WITHDRAWN);
    }

    public void expire() {
        requireStatus(Status.CORRECTIONS_REQUESTED);
        moveTo(Status.EXPIRED);
    }

    public void escalated() {
        this.escalatedAt = Instant.now();
    }

    public boolean isOpen() {
        return Status.OPEN.contains(status);
    }

    /** Краят на 7-дневния срок (общ с вписването) — само за {@code UNDER_REVIEW}/{@code CORRECTIONS_REQUESTED}. */
    public Instant deadline() {
        return LegalDeadline.endOf(statusSince, LegalDeadline.REVIEW_DAYS);
    }

    private void moveTo(Status next) {
        this.status = next;
        this.statusSince = Instant.now();
    }

    private void requireStatus(Status... allowed) {
        if (!Set.of(allowed).contains(status)) {
            throw new DomainException("Заявлението за заличаване не позволява това действие в статус " + status + ".");
        }
    }

    public RegistryIdentifier id() { return id; }
    public RegistryIdentifier registryRecordId() { return registryRecordId; }
    public Instant createdAt() { return createdAt; }
    public Status status() { return status; }
    public Instant statusSince() { return statusSince; }
    public Optional<DeclarantCapacity> capacity() { return Optional.ofNullable(capacity); }
    public Optional<String> reviewNote() { return Optional.ofNullable(reviewNote); }
    public Optional<String> instructions() { return Optional.ofNullable(instructions); }
    public Optional<Instant> escalatedAt() { return Optional.ofNullable(escalatedAt); }
}
