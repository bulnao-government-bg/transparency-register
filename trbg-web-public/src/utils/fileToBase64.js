// Огледално на бекенд лимита за base64 прикачени файлове (~15MB суров файл, виж
// application.yml max-swallow-size коментара) — без тази проверка голям сканиран PDF
// може да увисне/OOM-не таба преди дори да стигне до заявката (виж код ревюто от
// 2026-09-05).
const MAX_FILE_SIZE_BYTES = 15 * 1024 * 1024;

/** Чете файл (File обект от `<input type="file">`) и връща само base64 частта (без `data:...;base64,` префикса). */
export function fileToBase64(file) {
  if (file.size > MAX_FILE_SIZE_BYTES) {
    return Promise.reject(new Error("Файлът е твърде голям (макс. 15 MB)."));
  }
  return new Promise((resolve, reject) => {
    const reader = new FileReader();
    reader.onload = () => {
      const result = reader.result;
      const base64 = result.substring(result.indexOf(",") + 1);
      resolve(base64);
    };
    reader.onerror = reject;
    reader.readAsDataURL(file);
  });
}
