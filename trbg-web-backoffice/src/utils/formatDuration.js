/**
 * Превежда Java {@code Duration.toString()} (ISO-8601, напр. "PT5881H9M37.331448S") в четим
 * български текст ("245 дни, 1 час") — вместо суровия ISO низ, показван преди в справката
 * "Просрочено вписани срещи" (UX преглед, бъг 1.1). Java Duration няма дневен компонент
 * (винаги PT..H, часовете могат да надхвърлят 24), затова дните тук се извеждат ръчно.
 */
export function formatDuration(iso) {
  if (!iso) return "—";
  const match = /^(-)?P(?:T(?:(\d+)H)?(?:(\d+)M)?(?:([\d.]+)S)?)?$/.exec(iso.trim());
  if (!match) return iso;
  const negative = Boolean(match[1]);
  const totalHours = Number(match[2] || 0);
  const minutes = Number(match[3] || 0);
  const seconds = Math.floor(Number(match[4] || 0));

  const days = Math.floor(totalHours / 24);
  const hours = totalHours % 24;

  const parts = [];
  if (days > 0) parts.push(`${days} ${daysWord(days)}`);
  if (days > 0 || hours > 0) parts.push(`${hours} ${hoursWord(hours)}`);
  if (days === 0 && hours === 0) {
    if (minutes > 0) parts.push(`${minutes} ${minutesWord(minutes)}`);
    else parts.push(`${seconds} ${secondsWord(seconds)}`);
  }

  return (negative ? "-" : "") + parts.join(", ");
}

function daysWord(n) {
  return n === 1 ? "ден" : "дни";
}
function hoursWord(n) {
  return n === 1 ? "час" : "часа";
}
function minutesWord(n) {
  return n === 1 ? "минута" : "минути";
}
function secondsWord(n) {
  return n === 1 ? "секунда" : "секунди";
}
