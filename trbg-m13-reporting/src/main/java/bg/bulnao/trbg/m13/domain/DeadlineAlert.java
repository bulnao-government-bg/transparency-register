package bg.bulnao.trbg.m13.domain;

import java.time.Instant;

/**
 * Оперативно предупреждение за изтичащ/просрочен срок (раздел 4.13 от
 * архитектурния документ) — обединява работния списък на М03 в единен изглед
 * за административен мониторинг.
 */
public record DeadlineAlert(String kind, String registryRecordId, String entryType, Instant deadline, boolean overdue) {

    public static final String KIND_UNDER_REVIEW = "UNDER_REVIEW";
    public static final String KIND_CORRECTIONS_REQUESTED = "CORRECTIONS_REQUESTED";
}
