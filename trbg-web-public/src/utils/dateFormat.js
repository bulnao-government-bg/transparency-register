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

/** Днешната дата по софийско време ("YYYY-MM-DD") — за горна граница на полета за минала дата. */
export function todayIso() {
  return SOFIA_DATE.format(new Date());
}

/** Ново копие на списъка, сортирано по ISO дата низходящо (най-новото първо) — навсякъде
 * където таблица показва дата, тя е водещият критерий за подредба. ISO низовете
 * ("YYYY-MM-DD"/пълен timestamp) се сравняват лексикографски, което съвпада с
 * хронологичната подредба. Записи без дата падат в края. */
export function sortByDateDesc(list, getDate) {
  return [...list].sort((a, b) => (getDate(b) || "").localeCompare(getDate(a) || ""));
}
