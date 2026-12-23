// trbg-web-public е вграден в trbg-app и се сервира от СЪЩИЯ произход
// (виж trbg-app/Dockerfile) — относителен път работи независимо от
// хост/IP/порт, през който е достъпен jar-ът (localhost, 192.168.x.x,
// домейн и т.н.). VITE_API_BASE_URL остава за локална разработка, когато
// `vite dev` (5173) и backend-ът (8080) са на различни портове.
const API_BASE_URL = import.meta.env.VITE_API_BASE_URL || "";
const TOKEN_KEY = "trbg_token";
// Огледално на AuthContext.jsx SESSION_KEY — дублирано тук (не импортирано), за да няма
// кръгова зависимост client.js↔AuthContext; пази пълно име/ЕГН/роля, затова 401 handler-ът
// по-долу трябва да го изчисти заедно с токена (виж код ревюто от 2026-09-05).
const SESSION_KEY = "trbg_session";

// sessionStorage, не localStorage: сесията умира със затваряне на таба/браузъра — нов вход през еАвт.
// (Страничен ефект: нов таб не наследява сесията, трябва нов вход.)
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

async function request(path, { method = "GET", body, auth = false, raw = false, silent = false } = {}) {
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
    // 401 = изтекъл/невалиден токен → директно на /login (задържане на грешката не
    // помага). НЕ 403 — там сесията е валидна, просто ролята няма право за този ресурс;
    // това го носи извикващата страница като нормална грешка, без да те изхвърля
    // (напр. представител на интереси отваря „Срещи" → фонов /draft-acts дава 403).
    // Бекендът връща 401 за неавтентикиран (SecurityConfig.authenticationEntryPoint).
    // silent: фонови заявки (напр. 60-сек. poll на баджа за непрочетени) не бутат
    // потребителя към /login при изтекъл токен — иначе празен таб, оставен отворен,
    // го изхвърля насред четене. Изтичането се хваща при следващото реално действие.
    if (auth && !silent && response.status === 401 && !window.location.pathname.startsWith("/login")) {
      setToken(null);
      sessionStorage.removeItem(SESSION_KEY);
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
  del: (path, opts) => request(path, { ...opts, method: "DELETE" }),
  raw: (path, opts) => request(path, { ...opts, raw: true }),
};

export { ApiError, API_BASE_URL };
