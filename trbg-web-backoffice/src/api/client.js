// trbg-web-backoffice е отделен деплоймънт (nginx, друг порт от trbg-app —
// виж scripts/pull-and-run.sh) и не може да разчита на относителен път.
// По подразбиране следва хоста, през който е отворена страницата в
// браузъра (работи "из кутията", когато е на СЪЩАТА машина като trbg-app,
// независимо дали е отворена през localhost, IP или домейн), на порт 8080.
// VITE_API_BASE_URL override-ва това при физическо разделяне на две машини.
// VITE_API_BASE_URL=same-origin (билдът за nginx шлюза, Dockerfile.gateway, ADR-0003) → относителни пътища
// (/api/...), шлюзът ги проксира към trbg-app; трябва изрично, защото празната стойност означава fallback към :8080.
const configuredApiBase = import.meta.env.VITE_API_BASE_URL;
const API_BASE_URL =
  configuredApiBase === "same-origin"
    ? ""
    : configuredApiBase || `${window.location.protocol}//${window.location.hostname}:8080`;
const TOKEN_KEY = "trbg_token";
export const SESSION_KEY = "trbg_backoffice_session";

export function getToken() {
  return sessionStorage.getItem(TOKEN_KEY);
}

export function setToken(token) {
  if (token) {
    sessionStorage.setItem(TOKEN_KEY, token);
  } else {
    sessionStorage.removeItem(TOKEN_KEY);
  }
}

class ApiError extends Error {
  constructor(status, body) {
    super(
      body?.message ||
        (status === 429
          ? "Твърде много заявки за кратко време. Изчакайте малко и опитайте отново."
          : `Заявката бе отхвърлена (${status}).`),
    );
    this.status = status;
    this.body = body;
  }
}

let renewal = null;

/**
 * Служебният токен е с твърд 30-мин живот. Вместо презареждане (и загуба на въведеното) —
 * нов вход с клиентския КЕП сертификат; важи само за същия потребител със същата роля.
 * Едновременните заявки чакат един и същ вход.
 */
function renewByCertificate() {
  renewal ??= request("/api/v1/auth/cert", { method: "POST" })
    .then((login) => {
      const session = JSON.parse(sessionStorage.getItem(SESSION_KEY) || "null");
      if (!session || login.username !== session.username || login.role !== session.role) return false;
      setToken(login.token);
      return true;
    })
    .catch(() => false)
    .finally(() => {
      renewal = null;
    });
  return renewal;
}

async function request(path, options = {}) {
  const { method = "GET", body, auth = false, raw = false, silent = false, renewed = false } = options;
  const headers = {};
  if (body !== undefined) {
    headers["Content-Type"] = "application/json";
  }
  if (auth) {
    const token = getToken();
    if (token) {
      headers["Authorization"] = `Bearer ${token}`;
    }
  }

  let response;
  try {
    response = await fetch(`${API_BASE_URL}${path}`, {
      method,
      headers,
      body: body !== undefined ? JSON.stringify(body) : undefined,
    });
  } catch {
    // Без връзка браузърът дава съобщение на английски („Failed to fetch“).
    throw new ApiError(0, { message: "Няма връзка със системата. Проверете интернет връзката и опитайте отново." });
  }

  if (!response.ok) {
    let payload = null;
    try {
      payload = await response.json();
    } catch {
      // тялото не е JSON — оставяме payload = null
    }
    // 401 = изтекъл/невалиден токен → директно на /login. НЕ 403 — там сесията е
    // валидна, ролята просто няма право за ресурса; извикващата страница го показва
    // като нормална грешка, без изход. Бекендът връща 401 за неавтентикиран
    // (SecurityConfig.authenticationEntryPoint).
    // silent: фонови заявки (60-сек. poll на баджа) не изхвърлят потребителя насред
    // четене при изтекъл токен — хваща се при следващото реално действие.
    if (auth && !silent && response.status === 401 && !window.location.pathname.startsWith("/login")) {
      // 401 идва от филтъра, преди заявката да е изпълнена — безопасно е да се повтори веднъж
      if (!renewed && (await renewByCertificate())) {
        return request(path, { ...options, renewed: true });
      }
      setToken(null);
      window.location.assign("/login");
    }
    throw new ApiError(response.status, payload);
  }

  // Защитна стена пред приложението (F5 „Request Rejected") връща HTML страница със статус 200
  // за блокирана PUT/DELETE заявка — без тази проверка UI показва успех, а нищо не е записано.
  if (method !== "GET" && (response.headers.get("content-type") || "").includes("text/html")) {
    throw new ApiError(response.status, {
      message: "Заявката бе блокирана преди да стигне до системата. Промяната не е записана — свържете се с администратор.",
    });
  }
  if (raw) {
    return response;
  }
  if (response.status === 204) {
    return null;
  }
  const contentType = response.headers.get("content-type") || "";
  if (contentType.includes("application/json")) {
    return response.json();
  }
  return response.text();
}

export const api = {
  get: (path, opts) => request(path, { ...opts, method: "GET" }),
  post: (path, body, opts) => request(path, { ...opts, method: "POST", body }),
  put: (path, body, opts) => request(path, { ...opts, method: "PUT", body }),
  delete: (path, opts) => request(path, { ...opts, method: "DELETE" }),
  raw: (path, opts) => request(path, { ...opts, raw: true }),
};

export { ApiError, API_BASE_URL };
