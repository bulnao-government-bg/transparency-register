package bg.bulnao.trbg.m09.domain;

import java.util.List;

/**
 * Данни от ТР, по които се преценява дали един вписан представител може да подпише сам:
 * за двата списъка — управители ({@code 00070}/{@code 00071}, начин {@code 00080}) и
 * представители ({@code 00100}/{@code 00101}/{@code 00102}, начин {@code 00110}).
 * {@code *People} е общият брой лица, ВКЛЮЧИТЕЛНО чужденците без ЕГН/ЛНЧ, които не се връщат в
 * {@code *Ids} (нямат идентификатор за насрещна проверка), но също трябва да подпишат при "заедно".
 * {@code representationNote} е свободният текст за начина на представляване (БУЛСТАТ
 * {@code RepresentationType/Description}); добавя се към причината само при "друг начин".
 */
public record SigningInfo(RepresentationMode managementMode, int managementPeople, List<String> managementIds,
                           RepresentationMode representationMode, int representationPeople,
                           List<String> representationIds, String representationNote) {

    public static final SigningInfo UNKNOWN = new SigningInfo(RepresentationMode.UNKNOWN, 0, List.of(),
            RepresentationMode.UNKNOWN, 0, List.of());

    public SigningInfo {
        managementIds = managementIds == null ? List.of() : List.copyOf(managementIds);
        representationIds = representationIds == null ? List.of() : List.copyOf(representationIds);
    }

    public SigningInfo(RepresentationMode managementMode, int managementPeople, List<String> managementIds,
                       RepresentationMode representationMode, int representationPeople,
                       List<String> representationIds) {
        this(managementMode, managementPeople, managementIds, representationMode, representationPeople,
                representationIds, null);
    }

    /** Лица без ЕГН/ЛНЧ (не фигурират в {@code *Ids}) — за журнала. */
    public int unidentifiedPeople() {
        return Math.max(0, managementPeople - managementIds.size())
                + Math.max(0, representationPeople - representationIds.size());
    }
}
