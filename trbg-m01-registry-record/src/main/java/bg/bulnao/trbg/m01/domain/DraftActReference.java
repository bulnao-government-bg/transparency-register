package bg.bulnao.trbg.m01.domain;

import java.time.Instant;
import java.util.Objects;
import java.util.Optional;

/**
 * Данни за проект на акт по чл. 3, ал. 1 ЗППИ, посочен от представителя на
 * интереси при вписване ("draftActs" в ekranRegistyr.xlsx, лист "form",
 * cardinality 1..*) — самостоятелно декларирани от РИ данни за КОИ проекти
 * лобира, различно от {@code bg.bulnao.trbg.m05.domain.DraftAct} (М05:
 * каноничният, независимо поддържан списък проекти + свързаните им срещи,
 * използван за публичния "законодателен отпечатък"). Съзнателно не се
 * обединява с М05 в тази версия — обединяване/равнение (по сигнатура/номер)
 * е бъдещ обхват, не част от текущата спецификация.
 *
 * @param actType          код от номенклатура ACTTYPE (М11) — сигнатура от НС / номер от ПОК / друго
 * @param actId            идентификатор на акта (сигнатура от НС и/или номер на консултация от ПОК) — по избор per spec
 * @param actLink          линк към страницата на акта — по избор per spec
 * @param actDescription   допълнителна информация (задължително поле per spec)
 * @param declaredAt       момент на деклариране (сървърно зададен при получаване на заявката, не от клиента) —
 *                         {@code Optional.empty()} за записи, съществували преди въвеждането на полето
 */
public record DraftActReference(
        String actType,
        Optional<String> actId,
        Optional<String> actLink,
        String actDescription,
        Optional<Instant> declaredAt
) {

    public DraftActReference {
        Objects.requireNonNull(actType, "actType");
        Objects.requireNonNull(actDescription, "actDescription");
        actId = actId == null ? Optional.empty() : actId;
        actLink = actLink == null ? Optional.empty() : actLink;
        declaredAt = declaredAt == null ? Optional.empty() : declaredAt;
    }

    /** Съкратен конструктор за обратна съвместимост (тестове/по-стар код) — без {@code declaredAt}. */
    public DraftActReference(String actType, Optional<String> actId, Optional<String> actLink, String actDescription) {
        this(actType, actId, actLink, actDescription, Optional.empty());
    }
}
