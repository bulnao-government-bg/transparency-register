import { useRef, useState } from "react";
import NomenclatureSelect from "./NomenclatureSelect";
import DateInput from "./DateInput";
import { registryLookups } from "../api/registryLookups";

export const EMPTY_PERSON = { identifierType: "EGN", identifier: "", givenName: "", middleName: "", familyName: "" };

const NO_NAMES = { givenName: "", middleName: "", familyName: "" };

/**
 * Идентификационни данни на физическо лице (TYPEID + имена) — spec поле "Person"
 * (ekranRegistyr.xlsx). Подредба в два реда: (1) Вид идентификатор + ЕГН/ЛНЧ/дата на раждане,
 * (2) Собствено име / Презиме / Фамилия — вместо естествен flex-wrap по ширина на контейнера
 * (предишното поведение чупеше грозно на 4+1 при по-тесен репийтебъл ред).
 *
 * <p>При избор на "Друг (дата на раждане)" (код {@code OTHER} в TYPEID) идентификаторът се
 * въвежда през {@link DateInput} вместо свободен текст — стойността е ISO {@code YYYY-MM-DD},
 * същия формат, в който се записва в базата (виж бекенд {@code BgNationalIdentifiers.isValidIsoDate}).
 *
 * <p>{@code enableLookup} включва autofill по ЕГН/ЛНЧ през ГРАО/регистъра на чужденци (RegiX, М09 —
 * виж {@code RegistryLookupsController#lookupNaturalPerson}), огледално на {@link module:./EntityIdentityFields}
 * за ЕИК. Имената са ЗАКЛЮЧЕНИ (readOnly) винаги, докато "Вид идентификатор" е ЕГН/ЛНЧ — единственият
 * начин да се отключат за ръчно въвеждане е потребителят изрично да избере "Друг (дата на раждане)"
 * (декларирайки, че лицето няма ЕГН/ЛНЧ). Резултатът от търсенето (намерено/не/грешка) НЕ отключва
 * нищо — не позволяваме непотвърдени от регистъра данни за представител при валиден ЕГН/ЛНЧ, дори
 * при временна недостъпност на регистъра. Полето за ЕГН/ЛНЧ самото остава редактируемо във всички
 * състояния, за да може да се коригира грешно въведен номер и да се опита пак. Ако лицето излезе
 * починало, имената НЕ се попълват изобщо (виж {@code searchNaturalPerson}). Ползва се за
 * представителя на интереси, възложителя (ФЛ) и ръчно добавените представители на ЮЛ (само за да
 * улесни въвеждането на име по ЕГН/ЛНЧ — не променя {@code Person.source}/{@code isManuallyEntered}).
 *
 * <p>{@code locked} — целият ред е readonly (вкл. вида идентификатор и ЕГН/ЛНЧ): за законните
 * представители на ЮЛ, дошли директно от автопопълването по ЕИК (ТР/Булстат) — тези данни не
 * се редактират и не се търсят повторно оттук.
 */
export default function PersonFields({ value, onChange, idPrefix, enableLookup = false, locked = false }) {
  const [lookupState, setLookupState] = useState("idle"); // idle | loading | found | not-found | error | limited
  const [terminal, setTerminal] = useState(false);
  // Последните стойности — отговорът на търсенето идва след await и не бива да връща стари.
  const latest = useRef();
  latest.current = { value, onChange };

  function set(field, fieldValue) {
    onChange({ ...value, [field]: fieldValue });
  }

  function setIdentifierType(type) {
    // Изчистваме идентификатора при смяна на вида — стар ЕГН/дата не е валиден за новия вид,
    // нито имената, дошли за него.
    setLookupState("idle");
    onChange({ ...value, ...NO_NAMES, identifierType: type, identifier: "" });
  }

  function setIdentifier(identifier) {
    // Заключените имена са на предишния идентификатор — искат ново търсене.
    setLookupState("idle");
    onChange({ ...value, ...NO_NAMES, identifier });
  }

  const isDateOfBirth = value.identifierType === "OTHER";
  const canLookup = !locked && enableLookup && (value.identifierType === "EGN" || value.identifierType === "LNZ");
  // Заключени, докато видът е ЕГН/ЛНЧ — единственото отключване е смяна на вида на "друг"
  // (виж класовия коментар). Изходът от търсенето вече не влияе на заключването.
  const namesLocked = locked || !isDateOfBirth;

  async function searchNaturalPerson() {
    if (!value.identifier) {
      return;
    }
    setLookupState("loading");
    // Отговор за идентификатор, който междувременно е сменен, не се прилага.
    const outdated = () => {
      const now = latest.current.value;
      if (now.identifier === value.identifier && now.identifierType === value.identifierType) return false;
      setLookupState("idle");
      return true;
    };
    try {
      const result = await registryLookups.naturalPerson(value.identifier, value.identifierType);
      if (outdated()) return;
      if (result && result.found) {
        if (!result.terminal) {
          const now = latest.current.value;
          latest.current.onChange({
            ...now,
            givenName: result.givenName || now.givenName,
            middleName: result.middleName || "",
            familyName: result.familyName || now.familyName,
          });
        }
        setTerminal(Boolean(result.terminal));
        setLookupState("found");
      } else {
        setTerminal(false);
        setLookupState("not-found");
      }
    } catch (err) {
      if (outdated()) return;
      setTerminal(false);
      setLookupState(err.status === 429 ? "limited" : "error");
    }
  }

  return (
    <>
      <div className="person-fields-row">
        <label>
          Вид идентификатор
          <NomenclatureSelect
            type="TYPEID"
            value={value.identifierType}
            onChange={setIdentifierType}
            required
            disabled={locked}
            includeBlankOption={false}
          />
        </label>
        <label>
          {isDateOfBirth ? "Дата на раждане" : "ЕГН/ЛНЧ"}
          {isDateOfBirth ? (
            <DateInput
              value={value.identifier}
              onChange={(iso) => set("identifier", iso)}
              required
              disabled={locked && Boolean(value.registryBirthDate)}
              id={idPrefix && `${idPrefix}-identifier`}
            />
          ) : locked ? (
            <input value={value.identifier} readOnly required maxLength={10} data-testid={idPrefix && `${idPrefix}-identifier`} />
          ) : canLookup ? (
            <span className="lookup-field">
              <input
                value={value.identifier}
                onChange={(e) => setIdentifier(e.target.value)}
                required
                maxLength={10}
                placeholder="10 цифри"
                data-testid={idPrefix && `${idPrefix}-identifier`}
              />
              <button
                type="button"
                className="lookup-button"
                onClick={searchNaturalPerson}
                disabled={!value.identifier || lookupState === "loading"}
              >
                {lookupState === "loading" ? "Търсене…" : "Търси"}
              </button>
            </span>
          ) : (
            <input
              value={value.identifier}
              onChange={(e) => set("identifier", e.target.value)}
              required
              maxLength={value.identifierType === "EGN" || value.identifierType === "LNZ" ? 10 : undefined}
              placeholder={value.identifierType === "EGN" || value.identifierType === "LNZ" ? "10 цифри" : undefined}
              data-testid={idPrefix && `${idPrefix}-identifier`}
            />
          )}
          {canLookup && (
            <span role="status" aria-live="polite">
              {lookupState === "not-found" && (
                <span className="lookup-hint lookup-hint-warn">
                  Не е намерено в ГРАО/регистъра на чужденци. Ако лицето няма ЕГН/ЛНЧ, изберете
                  "Друг (дата на раждане)" отгоре, за да въведете данните на ръка.
                </span>
              )}
              {lookupState === "error" && (
                <span className="lookup-hint lookup-hint-warn">Регистърът не е достъпен в момента — опитайте отново.</span>
              )}
              {lookupState === "limited" && (
                <span className="lookup-hint lookup-hint-warn">
                  Достигнат е лимитът от 30 справки по ЕГН/ЛНЧ на час — опитайте отново по-късно.
                </span>
              )}
              {lookupState === "found" && !terminal && (
                <span className="lookup-hint lookup-hint-ok">Данните са извлечени.</span>
              )}
              {lookupState === "found" && terminal && (
                <span className="lookup-hint lookup-hint-warn">По данни на регистъра лицето е починало.</span>
              )}
            </span>
          )}
        </label>
      </div>
      <div className="person-fields-row">
        <label>
          Собствено име
          <input
            value={value.givenName}
            onChange={(e) => set("givenName", e.target.value)}
            required
            readOnly={namesLocked}
            placeholder={namesLocked ? "Ще се попълни автоматично след търсене" : undefined}
          />
        </label>
        <label>
          Презиме/бащино име (по избор)
          <input
            value={value.middleName}
            onChange={(e) => set("middleName", e.target.value)}
            readOnly={namesLocked}
          />
        </label>
        <label>
          Фамилия
          <input
            value={value.familyName}
            onChange={(e) => set("familyName", e.target.value)}
            required
            readOnly={namesLocked}
            placeholder={namesLocked ? "Ще се попълни автоматично след търсене" : undefined}
          />
        </label>
      </div>
    </>
  );
}
