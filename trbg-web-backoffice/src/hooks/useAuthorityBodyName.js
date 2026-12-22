import { useNomenclature } from "./useNomenclature";

/** Резолвира код на орган по чл. 5 до четимо име, през M11 номенклатурата AREAOFINTEREST. */
export function useAuthorityBodyName() {
  const { items } = useNomenclature("AREAOFINTEREST");
  return (code) => {
    if (!code) return "—";
    return items.find((i) => i.code === code)?.name || code;
  };
}
