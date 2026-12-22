import { useNomenclature } from "../hooks/useNomenclature";

/** Единичен избор от номенклатура (М11) — <select> зареден през /api/v1/nomenclatures/{type}. */
export default function NomenclatureSelect({ type, value, onChange, required, placeholder = "Изберете...", label }) {
  const { items, loading } = useNomenclature(type);

  return (
    <select
      value={value}
      onChange={(e) => onChange(e.target.value)}
      required={required}
      disabled={loading}
      aria-label={label}
    >
      <option value="">{loading ? "Зареждане…" : placeholder}</option>
      {items.map((item) => (
        <option key={item.code} value={item.code}>
          {item.name}
        </option>
      ))}
    </select>
  );
}
