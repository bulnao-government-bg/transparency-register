/**
 * Копира текст в клипборда; връща true при успех. navigator.clipboard е достъпен само в
 * защитен контекст (HTTPS/localhost) — по HTTP на IP адрес ползваме стария execCommand.
 * Огледално в trbg-web-backoffice/src/utils/copyText.js.
 */
export async function copyText(text) {
  if (window.isSecureContext && navigator.clipboard) {
    try {
      await navigator.clipboard.writeText(text);
      return true;
    } catch {
      // пада към резервния начин
    }
  }
  const area = document.createElement("textarea");
  area.value = text;
  area.setAttribute("readonly", "");
  area.style.position = "fixed";
  area.style.opacity = "0";
  document.body.appendChild(area);
  area.select();
  try {
    return document.execCommand("copy");
  } catch {
    return false;
  } finally {
    area.remove();
  }
}
