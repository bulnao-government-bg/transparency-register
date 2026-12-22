package bg.bulnao.trbg.m01.domain;

import java.util.EnumSet;
import java.util.Set;

/**
 * Нормативно фиксирани състояния на вписването по чл. 7, ал. 4 от Наредба № Н-1:
 * "Регистърът предоставя достъпна, логически обвързана и проследима информация
 * за статуса и предприетите действия, с най-малко състоянията..."
 */
public enum RegistrationStatus {

    /** Партидата е създадена (стъпка "Самоличност" в съветника), но декларацията по чл. 5,
     * ал. 7 все още не е подадена — техническо предварително състояние, НЕ е част от
     * нормативния списък по чл. 7, ал. 4 (реалното "заявяване" настъпва едва с приета
     * декларация). Работният списък (М03) никога не го връща, защото пита само за
     * UNDER_REVIEW/CORRECTIONS_REQUESTED. От 2026-08-20 {@code findAccessibleBy} ВЕЧЕ ГО
     * ВРЪЩА в "Моите регистрации" (с действие "Подай декларация" — resume на стъпка 2,
     * виж {@code RegistryRecordController#findById} + {@code SelfRegistrationPage}); нощният
     * {@code DraftCleanupScheduler} затова спря да трие безусловно всяка DRAFT — вижте
     * коментара там за текущото поведение. */
    DRAFT,
    /** "заявяване" */
    SUBMITTED,
    /** "в процес на проверка" — вписване чрез упълномощено лице, чл. 7, ал. 1 от Наредбата. */
    UNDER_REVIEW,
    /** "указания за отстраняване на нередовности" — чл. 7, ал. 2 от Наредбата. */
    CORRECTIONS_REQUESTED,
    /** "вписване" */
    REGISTERED,
    /** "заличаване на заявените данни" — при неизпълнение на указанията в срок, чл. 7, ал. 3. */
    SUBMISSION_DATA_DELETED,
    /** "заличаване на вписването" — по заявление или служебно, чл. 8 от Наредбата. */
    DEREGISTERED;

    /** Статуси, при които партидата брои като "активна" за уникалността на ФЛ/ЮЛ+възложител
     * (виж {@code RegistryRecordService#submit}) — всичко освен DRAFT (недовършено, нощно се
     * трие — виж javadoc на {@link #DRAFT}) и терминалните SUBMISSION_DATA_DELETED/DEREGISTERED. */
    public static final Set<RegistrationStatus> ACTIVE_FOR_UNIQUENESS =
            EnumSet.of(SUBMITTED, UNDER_REVIEW, CORRECTIONS_REQUESTED, REGISTERED);
}
