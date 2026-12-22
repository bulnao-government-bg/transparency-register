package bg.bulnao.trbg.m09.port.in;

import bg.bulnao.trbg.kernel.Actor;
import bg.bulnao.trbg.m09.domain.LookupContext;
import bg.bulnao.trbg.m09.domain.Manager;
import bg.bulnao.trbg.m09.domain.PersonName;
import bg.bulnao.trbg.m09.domain.RegistrySubjectStatus;
import bg.bulnao.trbg.m09.domain.SigningInfo;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

/**
 * Справка в първичен регистър за предварително попълване при вписване/промяна
 * (М01/М02). Всяка справка се журнализира през М12. При недостъпност —
 * {@link Optional#empty()} (деградиран режим; формата се попълва ръчно).
 */
public interface LookupRegistrySubject {

    /**
     * @param identifierType стойност от номенклатура TYPEID ({@code EGN}/{@code LNZ}); при друга — не се прави справка
     */
    Optional<NaturalPerson> lookupNaturalPerson(String identifier, String identifierType, LookupContext context, Actor actor);

    Optional<LegalEntity> lookupLegalEntity(String registrationCode, LookupContext context, Actor actor);

    /**
     * За submit-time блокировка (М02) — само статус, без данните (за autofill виж
     * {@link #lookupNaturalPerson}/{@link #lookupLegalEntity}). Различава изрично
     * недостъпност от „не е терминален" — {@code UNAVAILABLE} блокира подаването
     * (виж {@code docs/regix-integration.md}), {@code OK} покрива и „жив", и
     * „не е намерен", и „изключена проверка" (env флаг off).
     */
    SubjectStatus checkPersonAlive(String identifier, String identifierType, LookupContext context, Actor actor);

    /**
     * Аналогично на {@link #checkPersonAlive}, но за ЮЛ (Представител на интереси/Възложител) —
     * връща и актуалните ЕГН/ЛНЧ на вписаните представляващи по ТР/БУЛСТАТ ({@link EntityStatus#found()}
     * = {@code false} за чужди ЮЛ/НЕ Е НАМЕРЕН/недостъпен регистър — тогава представителите не могат
     * да се потвърдят), за да провери извикващият (М02) дали декларираните "законни" представители
     * (виж {@code Person#source}) реално фигурират в регистъра, вместо да вярва сляпо на клиента.
     */
    EntityStatus checkEntityAlive(String registrationCode, LookupContext context, Actor actor);

    enum SubjectStatus { OK, TERMINAL, UNAVAILABLE }

    /** {@code signing} — начин на управление/представяне и брой лица (за преценка дали подпис сам стига). */
    record EntityStatus(SubjectStatus status, boolean found, List<String> representativeNationalIds,
                         SigningInfo signing, List<Manager> foreignRepresentatives) {
        public EntityStatus {
            representativeNationalIds = representativeNationalIds == null ? List.of() : List.copyOf(representativeNationalIds);
            signing = signing == null ? SigningInfo.UNKNOWN : signing;
            foreignRepresentatives = foreignRepresentatives == null ? List.of() : List.copyOf(foreignRepresentatives);
        }

        public EntityStatus(SubjectStatus status, boolean found, List<String> representativeNationalIds,
                             SigningInfo signing) {
            this(status, found, representativeNationalIds, signing, List.of());
        }

        public EntityStatus(SubjectStatus status, boolean found, List<String> representativeNationalIds) {
            this(status, found, representativeNationalIds, SigningInfo.UNKNOWN, List.of());
        }
    }

    /** {@code terminal} = починал (по данни на ГРАО/регистъра на чужденците). */
    record NaturalPerson(PersonName name, LocalDate birthDate, boolean terminal) {
    }

    /** {@code terminal} = прекратил дейност/заличен (по данни на ТР); {@code liquidationOrInsolvency} =
     * код от ТР за ликвидация/несъстоятелност (не е терминален) или {@code null}. */
    record LegalEntity(String name, String legalFormAbbr, String legalFormName, String wayOfManagement,
                        String wayOfRepresentation, List<Manager> representatives,
                        RegistrySubjectStatus status, boolean terminal, String liquidationOrInsolvency) {
    }
}
