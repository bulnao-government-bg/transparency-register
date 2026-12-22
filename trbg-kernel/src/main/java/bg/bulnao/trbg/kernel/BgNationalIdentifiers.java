package bg.bulnao.trbg.kernel;

import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.regex.Pattern;

/**
 * Проверки за формàта/контролната сума на българските идентификатори на физическо лице
 * (ЕГН/ЛНЧ) по номенклатура TYPEID (М11): {@code EGN}, {@code LNZ} (ЛНЧ), {@code OTHER}
 * (дата на раждане — за чужденци без ЕГН/ЛНЧ, spec: ekranRegistyr.xlsx поле "identifier",
 * {@code min=10, max=10}).
 *
 * <p>Пресметнато е тук (не в REST DTO слоя), защото е чист, framework-агностичен алгоритъм,
 * използваем и извън jakarta.validation контекста (напр. бъдещ реален RegiX адаптер в М09).
 */
public final class BgNationalIdentifiers {

    private static final int[] EGN_WEIGHTS = {2, 4, 8, 5, 10, 9, 7, 3, 6};
    private static final int[] LNCH_WEIGHTS = {21, 19, 17, 13, 11, 9, 7, 3, 1};
    // Precompiled — .matches("\\d{10}") иначе компилира нов Pattern при всяко извикване, на
    // hot path, викан от почти всяка identity-носеща заявка (виж код ревюто от 2026-09-05).
    private static final Pattern TEN_DIGITS = Pattern.compile("\\d{10}");

    private BgNationalIdentifiers() {
    }

    /** Тип идентификатор, определен от {@link #validate(String)}. */
    public enum PersonalIdentifierType {
        EGN, LNCH, INVALID
    }

    /** Резултат от {@link #validate(String)} — дали е валиден и от какъв вид. */
    public record PersonalIdentifierValidation(boolean valid, PersonalIdentifierType type) {
    }

    /**
     * Единна проверка за поле "ЕГН/ЛНЧ" без избор на вид (напр. служебно създаване на
     * потребители, М08) — за разлика от М01 "Вписване в регистъра", където видът се избира
     * изрично (виж {@code NationalIdValidator}) и {@link #isValidEgn}/{@link #isValidLnchFormat}
     * се викат директно спрямо избрания вид.
     *
     * <p>Последователност: (1) точно 10 цифри; (2) валиден ЕГН — контролна сума +
     * реална вградена дата на раждане ({@link #isValidEgn}); (3) ако не е ЕГН — валиден ЛНЧ
     * по неговата контролна сума ({@link #isValidLnchChecksum}); (4) иначе невалиден.
     */
    public static PersonalIdentifierValidation validate(String value) {
        if (value == null || !TEN_DIGITS.matcher(value).matches()) {
            return new PersonalIdentifierValidation(false, PersonalIdentifierType.INVALID);
        }
        if (isValidEgn(value)) {
            return new PersonalIdentifierValidation(true, PersonalIdentifierType.EGN);
        }
        if (isValidLnchChecksum(value)) {
            return new PersonalIdentifierValidation(true, PersonalIdentifierType.LNCH);
        }
        return new PersonalIdentifierValidation(false, PersonalIdentifierType.INVALID);
    }

    /**
     * ЕГН: 10 цифри, контролна сума по официалния тегловен алгоритъм (тегла
     * {@code 2,4,8,5,10,9,7,3,6}, остатък по модул 11; остатък 10 → контролна цифра 0),
     * плюс реална календарна дата на раждане, вградена в първите 6 цифри — месецът носи
     * офсет спрямо века: 01-12 за родени 1900-1999, +20 (21-32) за родени преди 1900
     * (1800-1899), +40 (41-52) за родени след 2000 (2000-2099); датата се проверява реално
     * (напр. 30 февруари се отхвърля), не само диапазон 1-31.
     */
    public static boolean isValidEgn(String value) {
        if (value == null || !TEN_DIGITS.matcher(value).matches()) {
            return false;
        }
        int[] d = BgDigits.toIntArray(value);
        if (!hasRealEgnBirthDate(d)) {
            return false;
        }
        int sum = 0;
        for (int i = 0; i < 9; i++) {
            sum += d[i] * EGN_WEIGHTS[i];
        }
        int control = sum % 11;
        if (control > 9) {
            control = 0;
        }
        return control == d[9];
    }

    private static boolean hasRealEgnBirthDate(int[] d) {
        int year2 = d[0] * 10 + d[1];
        int rawMonth = d[2] * 10 + d[3];
        int day = d[4] * 10 + d[5];
        int century;
        int month;
        if (rawMonth >= 1 && rawMonth <= 12) {
            century = 1900;
            month = rawMonth;
        } else if (rawMonth >= 21 && rawMonth <= 32) {
            century = 1800; // родени преди 1900 г.
            month = rawMonth - 20;
        } else if (rawMonth >= 41 && rawMonth <= 52) {
            century = 2000; // родени след 2000 г.
            month = rawMonth - 40;
        } else {
            return false;
        }
        try {
            LocalDate.of(century + year2, month, day);
            return true;
        } catch (DateTimeException e) {
            return false;
        }
    }

    /**
     * ЛНЧ по официалния тегловен алгоритъм (тегла {@code 21,19,17,13,11,9,7,3,1}, остатък по
     * модул 10 — за разлика от ЕГН, тук остатъкът винаги е валидна цифра 0-9, без специален
     * случай). Ползвайте тук, не {@link #isValidLnchFormat}, когато трябва реална checksum
     * проверка (напр. {@link #validate}, стъпка 3 — стойността вече е отхвърлена като ЕГН).
     */
    public static boolean isValidLnchChecksum(String value) {
        if (value == null || !TEN_DIGITS.matcher(value).matches()) {
            return false;
        }
        int[] d = BgDigits.toIntArray(value);
        int sum = 0;
        for (int i = 0; i < 9; i++) {
            sum += d[i] * LNCH_WEIGHTS[i];
        }
        int control = sum % 10;
        return control == d[9];
    }

    /**
     * ЛНЧ: само формат (10 цифри) — НЕ контролна сума. Пазено отделно от
     * {@link #isValidLnchChecksum} за М01 "Вписване в регистъра", където видът {@code LNZ} се
     * избира изрично от деклариращия (виж {@code NationalIdValidator}) — там реално издадени,
     * но checksum-невалидни ЛНЧ номера не бива да се отхвърлят само заради самия избор на вид
     * (известен проблем на практика — виж бележките в общността).
     */
    public static boolean isValidLnchFormat(String value) {
        return value != null && TEN_DIGITS.matcher(value).matches();
    }

    /**
     * Определя вида на 10-цифрен идентификатор БЕЗ строга ЛНЧ checksum проверка — за
     * разлика от {@link #validate}, който Е строг и по двете (checksum). Целта тук е
     * различна: не валидираме НОВО въведен идентификатор при регистрация (там си стои
     * {@link #validate}), а познаваме типа на ВЕЧЕ приет идентификатор (напр. логнатата
     * сесия), за да сравним със съхранен {@code identifierType} (М01 {@code Person}) —
     * известен практически проблем е, че реално издадени ЛНЧ номера понякога не минават
     * официалната checksum формула (виж {@link #isValidLnchFormat} javadoc), затова тук
     * ЛНЧ се разпознава по формат, не checksum.
     *
     * @return {@code "EGN"} ако е checksum-валиден ЕГН; {@code "LNZ"} ако е 10 цифри и НЕ
     * е валиден ЕГН (третиран като ЛНЧ кандидат по формат); {@code null} ако изобщо не са
     * 10 цифри (напр. дата на раждане, TYPEID=OTHER — не приложимо за логин идентификатор)
     *
     * <p><b>Известно ограничение (обратният случай):</b> реален ЛНЧ номер, който случайно
     * ПОКРИВА и ЕГН checksum-а (и чиито първи 6 цифри се падат на реална календарна дата),
     * ще бъде класифициран тук като {@code "EGN"}, не {@code "LNZ"}. Ако това лице е вписано
     * в партида със съхранен {@code identifierType="LNZ"} (изборът, който самото то би
     * направило при регистрация), сравнението тип+стойност в
     * {@code RegistryRecord#isAccessibleBy} и еквивалентната JSONB заявка за листване
     * (М01 {@code RegistryRecordJpaRepository#findAccessibleBy}) ще откажат достъп въпреки
     * съвпадаща стойност на идентификатора — засяга малка, но не нулева част от реалните
     * ЛНЧ носители (грубо, единични проценти). Отказва затворено (deny, не грешен grant), но
     * е usability пропуск. Коректна поправка изисква съхранение на вида на идентификатора
     * авторитетно на ниво акаунт (не извеждане от цифрите) — извън обхвата тук, естествено
     * място е бъдещият reconciliation/sync проект, вече проследен в
     * docs/superpowers/specs/2026-08-20-identity-based-registry-access-design.md §4.
     */
    public static String typeIdCodeOf(String personIdentifier) {
        if (!isValidLnchFormat(personIdentifier)) {
            return null;
        }
        return isValidEgn(personIdentifier) ? "EGN" : "LNZ";
    }

    /**
     * Вярно за {@code EGN}/{@code LNZ}, плюс {@code LNCH} — синонимният код, връщан от M09/RegiX
     * страната (напр. {@code Manager#identifierType()}), а не от M01 TYPEID номенклатурата, но
     * означаващ същото (ЛНЧ). Централизирано тук (не inline на три места — M01 {@code Person},
     * M09 {@code ExternalRegistryService}), защото отговаря на въпроса "може ли RegiX (ГРАО/
     * регистър на чужденците) да потвърди тази самоличност" — идентична преценка навсякъде,
     * извън jakarta.validation контекста, затова живее до другите identifier проверки тук.
     */
    public static boolean isRegixVerifiableType(String identifierType) {
        return "EGN".equalsIgnoreCase(identifierType) || "LNZ".equalsIgnoreCase(identifierType)
                || "LNCH".equalsIgnoreCase(identifierType);
    }

    /**
     * Видът идентификатор в записа, който пазим: {@code EGN}, {@code LNZ} или {@code OTHER}. Приема и
     * друг регистър на буквите и изписването на регистрите {@code LNCH}.
     *
     * @return {@code null} за всичко друго
     */
    public static String canonicalTypeId(String identifierType) {
        if (identifierType == null) {
            return null;
        }
        return switch (identifierType.toUpperCase(java.util.Locale.ROOT)) {
            case "EGN" -> "EGN";
            case "LNZ", "LNCH" -> "LNZ";
            case "OTHER" -> "OTHER";
            default -> null;
        };
    }

    /** Дата на раждане (TYPEID={@code OTHER}) — реален календарен ISO-8601 (YYYY-MM-DD). */
    public static boolean isValidIsoDate(String value) {
        if (value == null) {
            return false;
        }
        try {
            LocalDate.parse(value);
            return true;
        } catch (DateTimeParseException e) {
            return false;
        }
    }

}
