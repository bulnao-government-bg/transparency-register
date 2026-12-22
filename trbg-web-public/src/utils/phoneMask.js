/**
 * Мобилен телефон: национален формат 0XXXXXXXXX (10 цифри) или международен формат E.164
 * +<код на държавата><номер> (8–15 цифри след "+"), за да се приемат и чуждестранни номера. Маскира
 * входа докато потребителят пише (само цифри, най-много един водещ "+", отрязва излишните
 * цифри) — огледално на {@code maskEgn}/{@code maskActIdentifier} по конвенцията в тази папка.
 */
export const PHONE_PATTERN = "(\\+[1-9][0-9]{7,14}|0[0-9]{9})";

export function maskPhone(raw) {
  const hasPlus = raw.trimStart().startsWith("+");
  const digits = raw.replace(/\D/g, "").slice(0, hasPlus ? 15 : 10);
  return hasPlus ? `+${digits}` : digits;
}
