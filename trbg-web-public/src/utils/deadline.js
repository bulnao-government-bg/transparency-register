/**
 * Изчислява дни до/след даден срок (ISO дата или timestamp) — за активни индикатори за срок
 * ("остават Х дни") вместо статичен дребен текст под таблицата (UX преглед, т. 12).
 */
export function daysUntil(deadlineIso) {
  const deadline = new Date(deadlineIso);
  const now = new Date();
  const startOfDeadline = new Date(deadline.getFullYear(), deadline.getMonth(), deadline.getDate());
  const startOfNow = new Date(now.getFullYear(), now.getMonth(), now.getDate());
  return Math.round((startOfDeadline.getTime() - startOfNow.getTime()) / (1000 * 60 * 60 * 24));
}

/**
 * Краят на последния ден от срок в дни (софийска дата на събитието + дните); ако е събота или неделя —
 * на следващия понеделник. Огледално на kernel LegalDeadline в бекенда.
 */
export function deadlineAfter(fromIso, days) {
  const [year, month, day] = new Date(fromIso).toLocaleDateString("en-CA", { timeZone: "Europe/Sofia" }).split("-").map(Number);
  const last = new Date(year, month - 1, day + days, 23, 59, 59);
  while (last.getDay() === 0 || last.getDay() === 6) last.setDate(last.getDate() + 1);
  return last.toISOString();
}

function daysWord(n) {
  return n === 1 ? "ден" : "дни";
}

/**
 * Краят на 3-дневния прозорец за корекция/оттегляне на среща (чл. 10, ал. 3 от Наредбата),
 * броен от `registeredAt`. `null`, ако липсва дата на вписване.
 */
export function meetingCorrectionDeadline(registeredAtIso) {
  return registeredAtIso ? deadlineAfter(registeredAtIso, 3) : null;
}

/** {label, tone} за DeadlineChip.jsx — tone: "overdue" (просрочено), "warn" (≤2 дни), "ok". */
export function deadlineChipInfo(deadlineIso) {
  if (!deadlineIso) return null;
  const days = daysUntil(deadlineIso);
  if (days < 0) return { label: `просрочено с ${Math.abs(days)} ${daysWord(Math.abs(days))}`, tone: "overdue" };
  if (days === 0) return { label: "изтича днес", tone: "warn" };
  if (days <= 2) return { label: `остават ${days} ${daysWord(days)}`, tone: "warn" };
  return { label: `остават ${days} ${daysWord(days)}`, tone: "ok" };
}
