import { createContext, useCallback, useContext, useEffect, useMemo, useState } from "react";
import { api, setToken, getToken, SESSION_KEY } from "../api/client";

const AuthContext = createContext(null);

/** Неактивност до автоматичен изход — огледално на 30-мин живот на токена в JwtService. */
const IDLE_LIMIT_MS = 30 * 60 * 1000;
const CHECK_EVERY_MS = 30 * 1000;

function loadSession() {
  const raw = sessionStorage.getItem(SESSION_KEY);
  if (!raw) return null;
  try {
    return JSON.parse(raw);
  } catch {
    return null;
  }
}

function saveSession(session) {
  if (session) {
    sessionStorage.setItem(SESSION_KEY, JSON.stringify(session));
  } else {
    sessionStorage.removeItem(SESSION_KEY);
  }
}

const INTERNAL_ROLES = new Set(["AUDIT_OFFICE_OFFICIAL", "ADMINISTRATOR"]);

export function AuthProvider({ children }) {
  const [session, setSession] = useState(() => (getToken() ? loadSession() : null));
  // Служебният вход е с клиентски КЕП сертификат (проверен от nginx). Опитваме
  // POST /api/v1/auth/cert при зареждане; ако не е зад такъв прокси (текущ деплой),
  // ендпойнтът връща 401 и падаме на eAuth панела в LoginPage.
  const [certChecked, setCertChecked] = useState(() => !!session);
  const [noAccess, setNoAccess] = useState(false); // валиден сертификат, но не служебна роля

  const [certError, setCertError] = useState(null); // отменен КЕП или доставчикът му не отговаря (400 със съобщение)

  const applyLogin = useCallback((response) => {
    if (!INTERNAL_ROLES.has(response.role)) {
      setToken(null);
      // .status = 403 — иначе catch-ът по-долу (err?.status === 403) не разпознава този
      // случай и пада тихо на eAuth панела вместо да покаже "Нямате достъп" (виж код
      // ревюто от 2026-09-05).
      const error = new Error("Този потребител няма достъп до back-office интерфейса на Сметната палата.");
      error.status = 403;
      throw error;
    }
    setToken(response.token);
    const next = { username: response.username, role: response.role, fullName: response.fullName };
    saveSession(next);
    setSession(next);
    return next;
  }, []);

  /** eAuth вход ({@code credentialToken} е dev mock ЕГН/ЛНЧ) — резервен, докато cert-терминацията не е активна. */
  const login = useCallback(
    async (credentialToken) => applyLogin(await api.post("/api/v1/auth/eauth/login", { credentialToken })),
    [applyLogin]
  );

  const logout = useCallback(() => {
    setToken(null);
    saveSession(null);
    setSession(null);
    // Не пипаме certChecked — сертификатът остава в браузъра; истински изход е затваряне на браузъра.
  }, []);

  // Автоматичен изход след 30 мин без активност. Служебният токен се издава след проверка на КЕП
  // сертификата и е фиксиран на 30 мин — НЕ се подновява (бекендът отказва /auth/refresh за него,
  // ADR-0003), след изтичане cert потокът по-горе пак влиза прозрачно, ако браузърът даде сертификата.
  useEffect(() => {
    if (!session) return undefined;
    let lastActivity = Date.now();
    const markActive = () => {
      lastActivity = Date.now();
    };
    const events = ["pointerdown", "keydown", "wheel", "touchstart", "mousemove"];
    events.forEach((e) => window.addEventListener(e, markActive, { passive: true }));

    const expire = () => {
      logout();
      window.location.assign("/login");
    };
    const timer = setInterval(() => {
      if (Date.now() - lastActivity >= IDLE_LIMIT_MS) expire();
    }, CHECK_EVERY_MS);

    return () => {
      clearInterval(timer);
      events.forEach((e) => window.removeEventListener(e, markActive));
    };
  }, [session, logout]);

  // "mock" (dev ЕГН/ЛНЧ панел) или друго (saml/реален деплой — вход само с КЕП). null докато не дойде отговорът;
  // при грешка → "error" — никога пробният панел. Мок ендпойнтите връщат 404 извън mock режима, затова панелът там е безсмислен.
  const [eauthMode, setEauthMode] = useState(null);
  // Нов опит за проверка на сертификата (напр. след като е поставен КЕП) — задейства ефекта по-долу.
  const [certAttempt, setCertAttempt] = useState(0);
  useEffect(() => {
    api
      .get("/api/v1/auth/eauth/config")
      .then((cfg) => setEauthMode(cfg.mode))
      .catch(() => setEauthMode("error"));
  }, [certAttempt]);
  const retryCert = useCallback(() => {
    setNoAccess(false);
    setCertError(null);
    setCertChecked(false);
    setCertAttempt((n) => n + 1);
  }, []);

  useEffect(() => {
    if (session) return;
    let cancelled = false;
    api
      .post("/api/v1/auth/cert")
      .then((response) => {
        if (!cancelled) applyLogin(response);
      })
      .catch((err) => {
        if (!cancelled && err?.status === 403) setNoAccess(true);
        if (!cancelled && err?.status === 400) setCertError(err.message);
        // 401 / мрежова грешка → тих fallback към eAuth панела
      })
      .finally(() => {
        if (!cancelled) setCertChecked(true);
      });
    return () => {
      cancelled = true;
    };
  }, [session, applyLogin, certAttempt]);

  const value = useMemo(
    () => ({ session, isAuthenticated: !!session, certChecked, noAccess, certError, eauthMode, retryCert, login, logout }),
    [session, certChecked, noAccess, certError, eauthMode, retryCert, login, logout]
  );

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
}

export function useAuth() {
  const ctx = useContext(AuthContext);
  if (!ctx) {
    throw new Error("useAuth трябва да се ползва вътре в AuthProvider.");
  }
  return ctx;
}

export const ROLE_LABELS = {
  AUDIT_OFFICE_OFFICIAL: "Длъжностно лице на Сметната палата",
  ADMINISTRATOR: "Администратор",
};
