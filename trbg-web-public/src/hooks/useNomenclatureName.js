import { useNomenclature } from "./useNomenclature";

/**
 * Генеричен резолвер код→име за произволна М11 номенклатура — базата, върху която стъпват
 * тесните хукове (useAuthorityBodyName и т.н.). Централно място за поправка на "суров код
 * вместо четим текст" (UX преглед, бъг 1.1) — всеки нов екран трябва да минава оттук, не да
 * си пише ad-hoc lookup обект.
 */
export function useNomenclatureName(type) {
  const { items } = useNomenclature(type);
  return (code) => {
    if (!code) return "—";
    return items.find((i) => i.code === code)?.name || code;
  };
}
