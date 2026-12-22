/**
 * Кодове на ACTTYPE номенклатурата (М11), споделени между SelfRegistrationPage и
 * AddDraftActsPage.
 */
export const ACT_TYPE_CONSULTATION = "NUMOK";
export const ACT_TYPE_PARLIAMENT_SIGNATURE = "SIGNNA";
export const ACT_TYPE_OTHER = "OTHER";

/** Ред на опциите в "Вид на акта" — ПОК, НС, Друго/Няма (не азбучния/seed ред от бекенда). */
export const ACT_TYPE_ORDER = [ACT_TYPE_CONSULTATION, ACT_TYPE_PARLIAMENT_SIGNATURE, ACT_TYPE_OTHER];

/**
 * Input masking за идентификатора на проект на акт — филтрира/форматира входа докато
 * потребителят пише, така че да НЕ може да въведе символ, който нарушава очаквания формат
 * (изискване: проверката да не е само на бекенда, а фронтът да не позволява въвеждане, което
 * не спазва правилата). Бекендът (ValidActIdentifier) пак валидира финалната стойност —
 * това тук е UX слой, не замества бекенд проверката.
 *
 * - SIGNNA: NN-NNN-NN-X..X (сигнатура на акт от НС, до 5 цифри в последния сегмент) —
 *   потребителят пише само цифри, тиретата се вмъкват автоматично на правилните позиции.
 * - NUMOK: X..X-K (номер на консултация от strategy.bg, до 6 цифри) — суфиксът "-K" се
 *   добавя автоматично щом има поне 1 цифра (не се чака потребителят изрично да напише "k"/"K"
 *   — само цифри е достатъчно; позволява и copy-paste на пълния формат).
 * - друг/непознат actType (или без actType): без ограничение — полето е свободен текст.
 */
export function maskActIdentifier(actType, rawValue) {
  if (actType === ACT_TYPE_PARLIAMENT_SIGNATURE) {
    return maskParliamentSignature(rawValue);
  }
  if (actType === ACT_TYPE_CONSULTATION) {
    return maskConsultationNumber(rawValue);
  }
  return rawValue;
}

function maskParliamentSignature(raw) {
  const digits = raw.replace(/\D/g, "").slice(0, 12); // 2 + 3 + 2 + up to 5 цифри
  const seg1 = digits.slice(0, 2);
  const seg2 = digits.slice(2, 5);
  const seg3 = digits.slice(5, 7);
  const seg4 = digits.slice(7, 12);
  let result = seg1;
  if (seg2) result += "-" + seg2;
  if (seg3) result += "-" + seg3;
  if (seg4) result += "-" + seg4;
  return result;
}

function maskConsultationNumber(raw) {
  // Премахва ВСИЧКИ нецифрови символи (не само суфикс) — устойчиво на продължаващо писане СЛЕД
  // вече вмъкнатия "-K" (напр. потребителят пише "1", вижда "1-K", после пише "2" накрая →
  // "1-K2" суров вход → трябва да стане "12-K", не да изгуби "2"-цата).
  const digits = raw.replace(/\D/g, "").slice(0, 6);
  return digits ? `${digits}-K` : "";
}
