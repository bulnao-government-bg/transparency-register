package bg.bulnao.trbg.m04.domain;

import java.util.Optional;

/**
 * Тема на срещата, свързана с проект на акт — сигнатура от НС и/или номер на
 * консултация от ПОК (чл. 10, ал. 1, т. 4 от Наредбата). Поддържани чрез М09.
 *
 * <p>{@code actType}/{@code actLink}/{@code actDescription} са допълнителни,
 * незадължителни полета, огледални на {@code bg.bulnao.trbg.m01.domain.DraftActReference}
 * (М01) — попълват се, когато потребителят избере проект на акт от вече
 * декларираните данни на представител на интереси (виж
 * {@code GET /api/v1/registry-records/draft-acts}), вместо да въвежда свободен
 * текст. Не заменят {@code nationalAssemblySignature}/{@code pokConsultationNumber}
 * (нормативно изискваните полета по чл. 10, ал. 1, т. 4) — само ги допълват с
 * контекста от М01 (тип на акта, линк, допълнителна информация).
 */
public record DraftActReference(Optional<String> nationalAssemblySignature, Optional<String> pokConsultationNumber,
                                 Optional<String> actType, Optional<String> actLink, Optional<String> actDescription) {

    public DraftActReference {
        nationalAssemblySignature = nationalAssemblySignature == null ? Optional.empty() : nationalAssemblySignature;
        pokConsultationNumber = pokConsultationNumber == null ? Optional.empty() : pokConsultationNumber;
        actType = actType == null ? Optional.empty() : actType;
        actLink = actLink == null ? Optional.empty() : actLink;
        actDescription = actDescription == null ? Optional.empty() : actDescription;
    }

    /** Съкратен конструктор за извикванията без М01 контекст (обратна съвместимост в кода/тестовете). */
    public DraftActReference(Optional<String> nationalAssemblySignature, Optional<String> pokConsultationNumber) {
        this(nationalAssemblySignature, pokConsultationNumber, Optional.empty(), Optional.empty(), Optional.empty());
    }
}

