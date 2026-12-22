import { useNomenclatureName } from "./useNomenclatureName";

/**
 * Резолвира код на орган по чл. 5 до четимо име, през M11 номенклатурата
 * AREAOFINTEREST (пълен официален списък органи по чл. 5, вкл. общински
 * администрации — виж SignupPage/NewMeetingPage за същия избор при
 * регистрация/вписване на среща).
 */
export function useAuthorityBodyName() {
  return useNomenclatureName("AREAOFINTEREST");
}
