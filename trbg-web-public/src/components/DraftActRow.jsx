import NomenclatureSelect from "./NomenclatureSelect";
import {
  ACT_TYPE_CONSULTATION,
  ACT_TYPE_ORDER,
  ACT_TYPE_PARLIAMENT_SIGNATURE,
  maskActIdentifier,
} from "../utils/actIdentifierMask";

/**
 * Един ред "Проект на акт" — споделен между SelfRegistrationPage.jsx и AddDraftActsPage.jsx,
 * за да не се дублира логиката за lookup-hint/маркиране/линк бутон на две места.
 *
 * Замяна на текстовия hint "Заглавието е попълнено автоматично." със зелено маркиране на
 * самите полета (по искане на потребителя — по-ясно "на място", не отделен ред текст) +
 * бутон за отваряне на линка в нов таб + по-ясна визуална подредба (заглавен ред с
 * вид/идентификатор/премахни, отделен ред за линк+отваряне, отделен ред за описание).
 *
 * {@code lockDescriptionOnAutoFill} (по избор, по подразбиране false — SelfRegistrationPage/
 * AddDraftActsPage остават непроменени) — прави "Допълнителна информация" read-only, докато
 * lookup-ът е попълнил линка автоматично (само за М04's "Вписване на среща" стъпка 5 и
 * DraftActsPage.jsx засега — изрично opt-in per-употреба).
 * {@code optional} — целият ред е по избор (NewMeetingPage): отворен, но празен, не спира подаването.
 * {@code linkRequired} — сървърът не приема акт без линк (DraftActsPage). {@code noLinkHint} — какво се губи без него.
 */
export default function DraftActRow({ d, onUpdate, onRemove, canRemove, onIdBlur, lockDescriptionOnAutoFill = false, linkRequired = false, optional = false, noLinkHint }) {
  const isSearchable = d.actType === ACT_TYPE_CONSULTATION || d.actType === ACT_TYPE_PARLIAMENT_SIGNATURE;
  const isAutoFilled = isSearchable && d.lookupState === "found";

  /** Нов вид или номер: линкът и описанието от предишното търсене не се отнасят за него. */
  function changeKey(field, value) {
    if (value === d[field]) return;
    onUpdate(field, value);
    if (field === "actType" || isSearchable) onUpdate("actLink", "");
    if (d.lookupState === "found") onUpdate("actDescription", "");
    onUpdate("lookupState", "");
  }

  return (
    <div className={`draft-act-row${isAutoFilled ? " draft-act-row-ok" : ""}`}>
      <div className="draft-act-row-top">
        <NomenclatureSelect
          type="ACTTYPE"
          value={d.actType}
          onChange={(v) => changeKey("actType", v)}
          required={!optional}
          placeholder="Вид на акта..."
          orderCodes={ACT_TYPE_ORDER}
        />
        <input
          className="draft-act-id"
          placeholder={
            d.actType === ACT_TYPE_PARLIAMENT_SIGNATURE
              ? "напр. 51-554-01-179"
              : d.actType === ACT_TYPE_CONSULTATION
                ? "напр. 12582-K"
                : "Идентификатор (по избор)"
          }
          value={d.actId}
          onChange={(e) => changeKey("actId", maskActIdentifier(d.actType, e.target.value))}
          onBlur={onIdBlur}
        />
        {canRemove && (
          <button type="button" className="remove-row" onClick={onRemove}>
            Премахни
          </button>
        )}
      </div>

      <div className="draft-act-link-row">
        <input
          className={`draft-act-link${isAutoFilled ? " field-ok" : ""}`}
          placeholder={linkRequired ? "Линк към страницата" : "Линк към страницата (по избор)"}
          value={d.actLink}
          onChange={(e) => onUpdate("actLink", e.target.value)}
          readOnly={isAutoFilled || d.lookupState === "loading"}
          required={linkRequired}
          aria-label="Линк към страницата на акта"
        />
        <button
          type="button"
          className="open-link-button"
          disabled={!d.actLink}
          title="Отвори линка в нов прозорец"
          onClick={() => window.open(d.actLink, "_blank", "noopener,noreferrer")}
        >
          Отвори ↗
        </button>
      </div>
      {noLinkHint && d.actType && !d.actLink && d.lookupState !== "loading" && (
        <span className="lookup-hint lookup-hint-warn">{noLinkHint}</span>
      )}

      <textarea
        className={`draft-act-description${isAutoFilled ? " field-ok" : ""}`}
        placeholder="Допълнителна информация"
        value={d.actDescription}
        onChange={(e) => onUpdate("actDescription", e.target.value)}
        readOnly={lockDescriptionOnAutoFill && isAutoFilled}
        required={!optional}
      />

      {d.actType === ACT_TYPE_CONSULTATION && d.lookupState === "loading" && (
        <span className="lookup-hint">Търсене в Портала за обществени консултации...</span>
      )}
      {d.actType === ACT_TYPE_CONSULTATION && d.lookupState === "not-found" && (
        <span className="lookup-hint lookup-hint-warn">
          Не е намерена консултация с този номер — проверете идентификатора или попълнете линка ръчно.
        </span>
      )}
      {d.actType === ACT_TYPE_CONSULTATION && d.lookupState === "error" && (
        <span className="lookup-hint lookup-hint-warn">Порталът за обществени консултации не е достъпен в момента — попълнете линка ръчно.</span>
      )}
      {d.actType === ACT_TYPE_PARLIAMENT_SIGNATURE && d.lookupState === "loading" && (
        <span className="lookup-hint">Търсене в parliament.bg...</span>
      )}
      {d.actType === ACT_TYPE_PARLIAMENT_SIGNATURE && d.lookupState === "not-found" && (
        <span className="lookup-hint lookup-hint-warn">
          Не е намерен законопроект с тази сигнатура — проверете идентификатора или попълнете линка ръчно.
        </span>
      )}
      {d.actType === ACT_TYPE_PARLIAMENT_SIGNATURE && d.lookupState === "error" && (
        <span className="lookup-hint lookup-hint-warn">parliament.bg не е достъпен в момента — попълнете линка ръчно.</span>
      )}
    </div>
  );
}
