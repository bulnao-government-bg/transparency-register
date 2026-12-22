/**
 * Браузърните вградени съобщения за невалидни полета (required/type=email/pattern/...) следват
 * ЕЗИКА НА БРАУЗЪРА (OS/UI locale), не {@code <html lang="bg">} на страницата — затова при
 * англоезичен браузър потребителят вижда "Please fill out this field" въпреки че цялата
 * страница е на български. Единственият надежден начин да се override-нат е
 * {@code setCustomValidity()} на всяко поле, задействан от {@code invalid} събитието.
 *
 * Ползване: {@code useEffect(() => applyBulgarianValidationMessages(formRef.current), [])} —
 * закача се веднъж на формата (capture-фаза event delegation, работи за всички вложени
 * input/select/textarea, включително динамично добавени repeatable редове).
 */
const MESSAGE_BY_VALIDITY_KEY = {
  valueMissing: "Полето е задължително.",
  typeMismatch: "Въведете стойност в правилния формат (напр. имейл или дата).",
  patternMismatch: "Стойността не отговаря на очаквания формат.",
  tooShort: "Стойността е твърде къса.",
  tooLong: "Стойността е твърде дълга.",
  rangeUnderflow: "Стойността е твърде малка.",
  rangeOverflow: "Стойността е твърде голяма.",
  stepMismatch: "Невалидна стъпка на стойността.",
  badInput: "Невалидна стойност.",
};

export function bulgarianValidationMessage(target) {
  const validity = target.validity;
  if (!validity || validity.valid) {
    return "";
  }
  for (const key of Object.keys(MESSAGE_BY_VALIDITY_KEY)) {
    if (validity[key]) {
      return MESSAGE_BY_VALIDITY_KEY[key];
    }
  }
  return "Невалидна стойност.";
}

/** Връща cleanup функция — извикайте я в useEffect return, за да махне слушателите. */
export function applyBulgarianValidationMessages(formEl) {
  if (!formEl) {
    return () => {};
  }
  const handleInvalid = (e) => {
    if (typeof e.target.setCustomValidity === "function") {
      e.target.setCustomValidity(bulgarianValidationMessage(e.target));
    }
  };
  const clearCustomValidity = (e) => {
    if (typeof e.target.setCustomValidity === "function") {
      e.target.setCustomValidity("");
    }
  };
  formEl.addEventListener("invalid", handleInvalid, true);
  formEl.addEventListener("input", clearCustomValidity, true);
  formEl.addEventListener("change", clearCustomValidity, true);
  return () => {
    formEl.removeEventListener("invalid", handleInvalid, true);
    formEl.removeEventListener("input", clearCustomValidity, true);
    formEl.removeEventListener("change", clearCustomValidity, true);
  };
}
