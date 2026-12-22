import { useNomenclature } from "../hooks/useNomenclature";

/**
 * Подрежда номенклатурните стойности: {@code orderCodes} (ако е зададен) фиксира изричен ред
 * за изброените кодове (остатъкът пада накрая в реда, върнат от бекенда) — за кратки curated
 * списъци, където желаният ред не съвпада с азбучния/seed реда (напр. ACTTYPE: ПОК, НС,
 * Друго/Няма). Иначе {@code pinCode} (ако е зададен и присъства сред стойностите) отива първи,
 * останалите — по избор ({@code sortAlphabetically}) по кирилско име A-Я, иначе в реда,
 * върнат от бекенда (М11 seed ред, обичайно смислен за кратки curated списъци като
 * TYPEID/LTYPE — там НЕ искаме азбучно разбъркване).
 */
function orderItems(items, sortAlphabetically, pinCode, orderCodes) {
  if (orderCodes?.length) {
    const remaining = new Map(items.map((i) => [i.code, i]));
    const ordered = [];
    for (const code of orderCodes) {
      const item = remaining.get(code);
      if (item) {
        ordered.push(item);
        remaining.delete(code);
      }
    }
    return [...ordered, ...remaining.values()];
  }
  const pinned = pinCode ? items.filter((i) => i.code === pinCode) : [];
  const rest = pinCode ? items.filter((i) => i.code !== pinCode) : items;
  const ordered = sortAlphabetically ? [...rest].sort((a, b) => a.name.localeCompare(b.name, "bg")) : rest;
  return [...pinned, ...ordered];
}

/** Единичен избор от номенклатура (М11) — <select> зареден през /api/v1/nomenclatures/{type}. */
export default function NomenclatureSelect({
  type,
  value,
  onChange,
  required,
  placeholder = "Изберете...",
  sortAlphabetically = false,
  pinCode,
  orderCodes,
  disabled = false,
  includeBlankOption = true,
}) {
  const { items, loading } = useNomenclature(type);
  const ordered = orderItems(items, sortAlphabetically, pinCode, orderCodes);
  // Докато се зарежда, винаги показваме placeholder (иначе празен select преди данните да дойдат) —
  // includeBlankOption=false само маха избираемата "Изберете..." опция след зареждане, за полета с
  // разумна стойност по подразбиране (напр. TYPEID=EGN в PersonFields).
  const showBlankOption = loading || includeBlankOption;

  return (
    <select
      value={value}
      onChange={(e) => onChange(e.target.value)}
      required={required}
      disabled={loading || disabled}
    >
      {showBlankOption && <option value="">{loading ? "Зареждане..." : placeholder}</option>}
      {ordered.map((item) => (
        <option key={item.code} value={item.code}>
          {item.name}
        </option>
      ))}
    </select>
  );
}
