/** JS огледало на BgNationalIdentifiers (trbg-kernel) — за полета "ЕГН/ЛНЧ" без избор на вид. */

const EGN_WEIGHTS = [2, 4, 8, 5, 10, 9, 7, 3, 6];
const LNCH_WEIGHTS = [21, 19, 17, 13, 11, 9, 7, 3, 1];

const DAYS_IN_MONTH = [31, 29, 31, 30, 31, 30, 31, 31, 30, 31, 30, 31]; // февруари: 29, isRealDate проверява годината отделно

function isRealDate(year, month, day) {
  if (month < 1 || month > 12 || day < 1) return false;
  const maxDay = month === 2 && !isLeapYear(year) ? 28 : DAYS_IN_MONTH[month - 1];
  return day <= maxDay;
}

function isLeapYear(year) {
  return (year % 4 === 0 && year % 100 !== 0) || year % 400 === 0;
}

/** 10 цифри, контролна сума по официалния тегловен алгоритъм, плюс реална вградена дата на
 * раждане (месец офсет +20 за родени преди 1900 г., +40 за родени след 2000 г.). */
export function isValidEgn(value) {
  if (!value || !/^\d{10}$/.test(value)) return false;
  const d = value.split("").map(Number);
  const year2 = d[0] * 10 + d[1];
  const rawMonth = d[2] * 10 + d[3];
  const day = d[4] * 10 + d[5];
  let century;
  let month;
  if (rawMonth >= 1 && rawMonth <= 12) {
    century = 1900;
    month = rawMonth;
  } else if (rawMonth >= 21 && rawMonth <= 32) {
    century = 1800;
    month = rawMonth - 20;
  } else if (rawMonth >= 41 && rawMonth <= 52) {
    century = 2000;
    month = rawMonth - 40;
  } else {
    return false;
  }
  if (!isRealDate(century + year2, month, day)) return false;
  const sum = d.slice(0, 9).reduce((acc, digit, i) => acc + digit * EGN_WEIGHTS[i], 0);
  let control = sum % 11;
  if (control > 9) control = 0;
  return control === d[9];
}

/** ЛНЧ по официалния тегловен алгоритъм (тегла 21,19,17,13,11,9,7,3,1, остатък по модул 10). */
export function isValidLnchChecksum(value) {
  if (!value || !/^\d{10}$/.test(value)) return false;
  const d = value.split("").map(Number);
  const sum = d.slice(0, 9).reduce((acc, digit, i) => acc + digit * LNCH_WEIGHTS[i], 0);
  return sum % 10 === d[9];
}

/** Последователност: (1) точно 10 цифри; (2) валиден ЕГН; (3) ако не — валиден ЛНЧ;
 * (4) иначе невалиден. Връща {valid, type: "EGN" | "LNCH" | "INVALID"}. */
export function validatePersonalIdentifier(value) {
  if (!value || !/^\d{10}$/.test(value)) {
    return { valid: false, type: "INVALID" };
  }
  if (isValidEgn(value)) {
    return { valid: true, type: "EGN" };
  }
  if (isValidLnchChecksum(value)) {
    return { valid: true, type: "LNCH" };
  }
  return { valid: false, type: "INVALID" };
}
