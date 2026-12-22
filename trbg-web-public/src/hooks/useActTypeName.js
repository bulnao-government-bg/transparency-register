import { useNomenclatureName } from "./useNomenclatureName";

/**
 * Резолвира код на вид на акта по чл. 3, ал. 1 ЗППИ (напр. "OTHER"/"NUMOK") до четимо име,
 * през M11 номенклатурата ACTTYPE — вместо суровия код, показван преди в „Проекти на актове"
 * и детайла на срещата (UX преглед, бъг 1.1).
 */
export function useActTypeName() {
  return useNomenclatureName("ACTTYPE");
}
