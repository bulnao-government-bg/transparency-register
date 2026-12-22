package bg.bulnao.trbg.m01.domain;

import bg.bulnao.trbg.kernel.BgNationalIdentifiers;

import java.util.Objects;
import java.util.Optional;

/**
 * Идентификационни данни на физическо лице — споделен стойностен обект,
 * ползван на три места в "Lobbyist" обекта по спецификацията на вписването
 * (ekranRegistyr.xlsx, лист "form"): (1) представителя на интереси, когато е
 * физическо лице ({@link NaturalPersonParticulars}), (2) всеки представляващ
 * на юридическо лице ({@link LegalEntityParticulars#representatives()}), и
 * (3) физическото лице възложител при възмездно представителство
 * ({@link NaturalPersonPrincipal}).
 *
 * @param identifierType  код от номенклатура TYPEID (М11) — ЕГН/ЛНЧ/друго (дата на раждане)
 * @param identifier      стойността, в зависимост от identifierType (чл. 20 ЗППИ — не влиза в публичните проекции)
 * @param givenName       собствено име
 * @param middleName      презиме/бащино име (по избор — spec: "Middle Name(s)", 0..1)
 * @param familyName      фамилия
 * @param source          само за {@link LegalEntityParticulars#representatives()}: {@code "REGIX"} (законен
 *                        представител, автопопълнен от ТР/БУЛСТАТ) или {@code "MANUAL"} (упълномощен, въведен
 *                        на ръка) — определя дали М02 прави допълнителна RegiX проверка при подаване на
 *                        декларация (законните вече идват потвърдени от регистъра, не се проверяват повторно).
 *                        Празно за представителя на интереси и за възложителя (там няма такова разграничение).
 */
public record Person(
        String identifierType,
        String identifier,
        String givenName,
        Optional<String> middleName,
        String familyName,
        Optional<String> source
) {

    public Person {
        Objects.requireNonNull(identifierType, "identifierType");
        Objects.requireNonNull(identifier, "identifier");
        Objects.requireNonNull(givenName, "givenName");
        Objects.requireNonNull(familyName, "familyName");
        middleName = middleName == null ? Optional.empty() : middleName;
        // "" се третира като отсъстващ (fail-safe: isManuallyEntered() приема непознато/празно
        // за "ръчно въведен", а не обратното).
        source = source == null || source.map(String::isBlank).orElse(false) ? Optional.empty() : source;
    }

    /** Удобство за местата без представители (представител на интереси, възложител). */
    public Person(String identifierType, String identifier, String givenName,
                  Optional<String> middleName, String familyName) {
        this(identifierType, identifier, givenName, middleName, familyName, Optional.empty());
    }

    /** Whitelist на "REGIX" (не blacklist на "MANUAL") — всяка друга/липсваща стойност се третира
     * като ръчно въведена, за да не пропусне проверката по подразбиране при непозната стойност. */
    public boolean isManuallyEntered() {
        return !source.map("REGIX"::equalsIgnoreCase).orElse(false);
    }

    /** ЕГН/ЛНЧ — потвърждаеми чрез RegiX (ГРАО/регистър на чужденците, виж
     * {@code LookupRegistrySubject#checkPersonAlive}). Ползва се, за да заключи имената на ФЛ
     * в "Промяна на обстоятелства" (виж {@code RegistryRecordController.applyChange}) — щом
     * регистърът вече потвърждава самоличността, самостоятелна редакция на името оттук е
     * забранена (би разминала записа ни с ГРАО); при друг тип идентификатор няма потвърждение,
     * значи собственикът остава единственият начин за поправка. Делегира на
     * {@link BgNationalIdentifiers#isRegixVerifiableType} — една проверка, споделена и от М09
     * ({@code ExternalRegistryService}), вместо inline копие на всяко от местата. */
    public boolean hasVerifiableIdentifier() {
        return BgNationalIdentifiers.isRegixVerifiableType(identifierType);
    }

    /** Пълно име за display/публични проекции (не се използва за идентификация). */
    public String fullName() {
        return middleName.map(m -> givenName + " " + m + " " + familyName)
                .orElse(givenName + " " + familyName);
    }
}
