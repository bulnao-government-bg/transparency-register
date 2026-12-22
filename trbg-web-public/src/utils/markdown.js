import { marked } from "marked";
import DOMPurify from "dompurify";

// Съдържанието на информационните страници се пише от администратор (доверена роля),
// но пак минава през DOMPurify — компрометиран акаунт не бива да може да инжектира скрипт.
marked.setOptions({ gfm: true, breaks: false });

export function renderMarkdown(source) {
  const html = marked.parse(source || "", { async: false });
  return DOMPurify.sanitize(html);
}
