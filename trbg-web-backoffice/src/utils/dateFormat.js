/**
 * Единен формат за визуализация на дати в системата: ДД-ММ-ГГГГ.
 * {@code value} може да е ISO дата ("YYYY-MM-DD") или пълен ISO timestamp
 * ("YYYY-MM-DDTHH:mm:ss...") — само първите 10 символа се ползват.
 */
export function formatDate(value) {
  if (!value) return "";
  const isoDate = value.length > 10 ? sofiaIsoDate(value) : value;
  const match = /^(\d{4})-(\d{2})-(\d{2})$/.exec(isoDate);
  if (!match) return value;
  const [, y, m, d] = match;
  return `${d}-${m}-${y}`;
}

const SOFIA_DATE = new Intl.DateTimeFormat("en-CA", { timeZone: "Europe/Sofia" });

/** Датата по софийско време ("YYYY-MM-DD") на ISO timestamp — както я смята сървърът. */
export function sofiaIsoDate(timestamp) {
  const date = new Date(timestamp);
  return Number.isNaN(date.getTime()) ? timestamp.slice(0, 10) : SOFIA_DATE.format(date);
}

/** Днешната дата по софийско време ("YYYY-MM-DD"). */
export function todayIso() {
  return SOFIA_DATE.format(new Date());
}

/** Началото и краят (до микросекунда, колкото пази базата) на софийския ден като UTC моменти. */
export function sofiaDayRange(isoDate) {
  const next = new Date(`${isoDate}T12:00:00Z`);
  next.setUTCDate(next.getUTCDate() + 1);
  const end = new Date(sofiaMidnight(next.toISOString().slice(0, 10)).getTime() - 1000);
  return [sofiaMidnight(isoDate).toISOString(), `${end.toISOString().slice(0, 19)}.999999Z`];
}

function sofiaMidnight(isoDate) {
  // лятно (+03) или зимно (+02) часово време; часът се сменя след полунощ, така че тя съществува точно веднъж
  const summer = new Date(`${isoDate}T00:00:00+03:00`);
  return SOFIA_DATE.format(summer) === isoDate ? summer : new Date(`${isoDate}T00:00:00+02:00`);
}

/** Ново копие на списъка, сортирано по ISO дата низходящо (най-новото първо) — виж
 * огледалната функция в trbg-web-public/src/utils/dateFormat.js. */
export function sortByDateDesc(list, getDate) {
  return [...list].sort((a, b) => (getDate(b) || "").localeCompare(getDate(a) || ""));
}
