/** Само цифри, максимум 10 символа — формат на ЕГН/ЛНЧ (десетзначен идентификатор). */
export function maskEgn(raw) {
  return raw.replace(/\D/g, "").slice(0, 10);
}
