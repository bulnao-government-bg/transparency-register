/**
 * Браузърните вградени съобщения за невалидни полета (required/type=email/pattern/...) следват
 * ЕЗИКА НА БРАУЗЪРА (OS/UI locale), не {@code <html lang="bg">} на страницата — затова при
 * англоезичен браузър потребителят вижда "Please fill out this field" въпреки че цялата
 * страница е на български. Единственият надежден начин да се override-нат е
 * {@code setCustomValidity()} на всяко поле, задействан от {@code invalid} събитието.
 *
 * Закача се веднъж за целия документ (main.jsx) — важи за всички форми.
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

function bulgarianValidationMessage(validity) {
  const key = Object.keys(MESSAGE_BY_VALIDITY_KEY).find((k) => validity[k]);
  return key ? MESSAGE_BY_VALIDITY_KEY[key] : "Невалидна стойност.";
}

export function installBulgarianValidationMessages() {
  const marked = new Set(); // полетата с наше съобщение — чуждите (напр. DateInput) не се пипат

  function clear(field) {
    if (marked.delete(field)) field.setCustomValidity("");
  }

  document.addEventListener("invalid", (e) => {
    if (!e.target.validity || e.target.validity.customError) return;
    e.target.setCustomValidity(bulgarianValidationMessage(e.target.validity));
    marked.add(e.target);
  }, true);
  document.addEventListener("input", (e) => clear(e.target), true);
  document.addEventListener("change", (e) => clear(e.target), true);
  // Поле, попълнено от справка (без input събитие), не бива да остане „невалидно“: преди всяко
  // подаване проверката започва начисто. Enter във форма също минава през click на бутона.
  document.addEventListener("click", (e) => {
    if (e.target.closest?.("button, input[type=submit]")) [...marked].forEach(clear);
  }, true);
}
