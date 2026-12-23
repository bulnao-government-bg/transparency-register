import { useRef, useState } from "react";
import NomenclatureSelect from "./NomenclatureSelect";
import { registryLookups } from "../api/registryLookups";

export const EMPTY_ENTITY_IDENTITY = {
  registrationCountry: "BG",
  registeringAuthorityName: "",
  identifier: "",
  companyName: "",
};

const REGISTERING_AUTHORITY_BG = "Агенция по вписванията";

/**
 * Идентификационни данни на юридическо лице — spec поле "Legal Person" (ekranRegistyr.xlsx).
 *
 * <p>При {@code registrationCountry = BG}: "Наименование на органа по регистрация" и
 * "Наименование и правна форма" са ЗАКЛЮЧЕНИ (readOnly) винаги — единственият начин да се
 * отключат за ръчно въвеждане е потребителят изрично да смени "Държава по регистрация" на нещо
 * различно от България (декларирайки чужда регистрация). Изходът от търсенето в ТР/Булстат
 * (намерено/не/грешка) НЕ отключва нищо — не позволяваме непотвърдени от регистъра данни за
 * българско ЮЛ. ЕИК полето остава редактируемо във всички състояния, за да може да се коригира и
 * да се опита пак. Ако ЮЛ-то излезе прекратено/заличено, наименованието НЕ се попълва изобщо
 * (виж {@code searchCommercialRegister}).
 */
// Код от ТР (Deed/LiquidationOrInsolvency): Liquidation | Insolvency | InsolvencySecIns | InsolvencyThirdIns.
function liquidationLabel(code) {
  if (!code) {
    return null;
  }
  return code === "Liquidation" ? "в ликвидация" : "в производство по несъстоятелност";
}

export default function EntityIdentityFields({ value, onChange, onLookupResult }) {
  const [lookupState, setLookupState] = useState("idle"); // idle | loading | found | not-found | error
  const [terminal, setTerminal] = useState(false);
  const [liquidation, setLiquidation] = useState(null);
  const isBg = value.registrationCountry === "BG";
  const regixLocked = isBg;
  // Последните стойности — отговорът на търсенето идва след await и не бива да връща стари.
  const latest = useRef();
  latest.current = { value, onChange, onLookupResult };

  function set(field, fieldValue) {
    onChange({ ...value, [field]: fieldValue });
  }

  // Смяна на държавата или на българския ЕИК: наименованието, органът и представителите от ТР са на
  // предишното търсене.
  function replaceKey(patch) {
    setLookupState("idle");
    onChange({ ...value, ...patch, registeringAuthorityName: "", companyName: "" });
    if (isBg && (value.companyName || value.registeringAuthorityName)) {
      onLookupResult?.(null);
    }
  }

  function setCountry(country) {
    replaceKey({ registrationCountry: country });
  }

  function setIdentifier(identifier) {
    if (isBg) {
      replaceKey({ identifier });
    } else {
      set("identifier", identifier);
    }
  }

  async function searchCommercialRegister() {
    if (!value.identifier) {
      return;
    }
    setLookupState("loading");
    // Ново търсене: махаме данните от предишното (наименование, орган, представители от ТР), за да не
    // остане чужда/прекратена фирма при ново, неуспешно или терминално търсене.
    onChange({ ...value, registeringAuthorityName: "", companyName: "" });
    onLookupResult?.(null);
    // Отговор за ЕИК/държава, които междувременно са сменени, не се прилага.
    const outdated = () => {
      const now = latest.current.value;
      if (now.identifier === value.identifier && now.registrationCountry === value.registrationCountry) return false;
      setLookupState("idle");
      return true;
    };
    try {
      const result = await registryLookups.commercialRegister(value.identifier);
      if (outdated()) return;
      latest.current.onLookupResult?.(result);
      if (result && result.found) {
        if (!result.terminal) {
          latest.current.onChange({
            ...latest.current.value,
            registeringAuthorityName: result.registeringAuthorityName ?? "",
            companyName: result.companyName ?? "",
          });
        }
        setTerminal(Boolean(result.terminal));
        setLiquidation(liquidationLabel(result.liquidationOrInsolvency));
        setLookupState("found");
      } else {
        setTerminal(false);
        setLiquidation(null);
        setLookupState("not-found");
      }
    } catch (err) {
      if (outdated()) return;
      setTerminal(false);
      setLiquidation(null);
      setLookupState(err.status === 429 ? "limited" : "error");
    }
  }

  return (
    <>
      <label>
        Държава по регистрация
        <NomenclatureSelect
          type="COUNTRY"
          value={value.registrationCountry}
          onChange={setCountry}
          required
          sortAlphabetically
          pinCode="BG"
        />
      </label>
      <label>
        ЕИК/БУЛСТАТ (за България) или код/номер на дело (за чужд регистър)
        {isBg ? (
          <span className="lookup-field">
            <input
              value={value.identifier}
              onChange={(e) => setIdentifier(e.target.value)}
              inputMode="numeric"
              required
            />
            <button
              type="button"
              className="lookup-button"
              onClick={searchCommercialRegister}
              disabled={!value.identifier || lookupState === "loading"}
            >
              {lookupState === "loading" ? "Търсене…" : "Търси в ТР/Булстат"}
            </button>
          </span>
        ) : (
          <input value={value.identifier} onChange={(e) => setIdentifier(e.target.value)} required />
        )}
        <span role="status" aria-live="polite">
          {lookupState === "not-found" && (
            <span className="lookup-hint lookup-hint-warn">
              Не е намерено в ТР/Булстат по този ЕИК. Ако е чуждестранна регистрация, сменете
              "Държава по регистрация" отгоре, за да въведете данните на ръка.
            </span>
          )}
          {lookupState === "error" && (
            <span className="lookup-hint lookup-hint-warn">ТР/Булстат не е достъпен в момента — опитайте отново.</span>
          )}
          {lookupState === "limited" && (
            <span className="lookup-hint lookup-hint-warn">
              Достигнат е лимитът от 30 справки по ЕИК на час — опитайте отново по-късно.
            </span>
          )}
          {lookupState === "found" && !terminal && (
            <span className="lookup-hint lookup-hint-ok">Данните са извлечени.</span>
          )}
          {lookupState === "found" && terminal && (
            <span className="lookup-hint lookup-hint-warn">
              По данни на ТР юридическото лице е прекратило дейност / е заличено.
            </span>
          )}
          {lookupState === "found" && !terminal && liquidation && (
            <span className="lookup-hint lookup-hint-warn">
              По данни на ТР юридическото лице е {liquidation}.
            </span>
          )}
        </span>
      </label>
      <label>
        Наименование на органа по регистрация
        <input
          value={value.registeringAuthorityName}
          onChange={(e) => set("registeringAuthorityName", e.target.value)}
          required
          readOnly={regixLocked}
          placeholder={regixLocked ? `Ще се попълни автоматично (${REGISTERING_AUTHORITY_BG})` : undefined}
        />
      </label>
      <label>
        Наименование и правна форма
        <input
          value={value.companyName}
          onChange={(e) => set("companyName", e.target.value)}
          required
          readOnly={regixLocked}
          placeholder={regixLocked ? "Ще се попълни автоматично след търсене в ТР/Булстат" : undefined}
        />
      </label>
    </>
  );
}
