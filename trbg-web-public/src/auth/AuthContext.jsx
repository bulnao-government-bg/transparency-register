import { createContext, useCallback, useContext, useEffect, useMemo, useState } from "react";
import { api, setToken, getToken } from "../api/client";

const AuthContext = createContext(null);

const SESSION_KEY = "trbg_session";

/** Неактивност до автоматичен изход — огледално на 30-мин живот на токена в JwtService. */
const IDLE_LIMIT_MS = 30 * 60 * 1000;
/** Колко често най-много подновяваме токена при активност (не при всеки клик). */
const REFRESH_EVERY_MS = 5 * 60 * 1000;
const CHECK_EVERY_MS = 30 * 1000;
/** Флаг за LoginPage — да покаже защо е изхвърлен потребителят. */
export const IDLE_LOGOUT_FLAG = "trbg_idle_logout";
const SAML_STATE_KEY = "trbg_saml_state";
const SAML_SIGNUP_TICKET_KEY = "trbg_saml_signup_ticket";

/**
 * Старт на реалния еАвт вход: случаен nonce в sessionStorage + пълна навигация към SAML2 redirect-а.
 * Nonce-ът обвързва входа с този браузър (виж бекенда EauthOneTimeCodeStore) — иначе нападател би могъл
 * да прати на жертвата код от СВОЯ вход и да я вкара в акаунта си.
 */
export function beginSamlLogin() {
  const bytes = crypto.getRandomValues(new Uint8Array(32));
  const state = Array.from(bytes, (b) => b.toString(16).padStart(2, "0")).join("");
  sessionStorage.setItem(SAML_STATE_KEY, state);
  window.location.assign(`/saml2/authenticate/eauth?state=${state}`);
}

/** Чисто вътрешни back-office роли (Сметна палата) — нямат работа в публичния портал
 * (trbg-web-public), само в trbg-web-backoffice. Проверката е клиентска (бекендът обслужва
 * еднакво /api/v1/auth/eauth/login и за двата фронтенда), затова спира тук, преди да се запише
 * token/сесия, а не след навигация в /account. */
const INTERNAL_ONLY_ROLES = new Set(["AUDIT_OFFICE_OFFICIAL", "ADMINISTRATOR"]);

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

function toSession(response) {
  return {
    username: response.username,
    role: response.role,
    authorityBodyCode: response.authorityBodyCode,
    fullName: response.fullName,
  };
}

export function AuthProvider({ children }) {
  const [session, setSession] = useState(() => (getToken() ? loadSession() : null));
  // "mock" (dev ЕГН/ЛНЧ панел) или "saml" (реален бутон "Влез с еАвтентикация") — виж
  // AuthController#eauthConfig. null, докато не дойде отговорът — страниците не показват никакъв вход
  // междувременно (иначе в saml режим за миг би се виждал мок панелът). При грешка → "error": съобщение и нов опит, никога пробният панел.
  const [eauthMode, setEauthMode] = useState(null);

  const loadEauthMode = useCallback(() => {
    setEauthMode(null);
    api
      .get("/api/v1/auth/eauth/config")
      .then((cfg) => setEauthMode(cfg.mode))
      .catch(() => setEauthMode("error"));
  }, []);
  useEffect(loadEauthMode, [loadEauthMode]);

  function rejectInternalRole(response) {
    if (INTERNAL_ONLY_ROLES.has(response.role)) {
      throw new Error("Този потребител е за вътрешния back-office на Сметната палата — влезте през back-office интерфейса.");
    }
  }

  /** Вход — eAuth ({@code credentialToken} е dev mock ЕГН/ЛНЧ, виж EauthPanel), не парола. */
  const login = useCallback(async (credentialToken) => {
    const response = await api.post("/api/v1/auth/eauth/login", { credentialToken });
    rejectInternalRole(response);
    setToken(response.token);
    const next = toSession(response);
    saveSession(next);
    setSession(next);
    return next;
  }, []);

  function startSession(response) {
    rejectInternalRole(response);
    setToken(response.token);
    const next = toSession(response);
    saveSession(next);
    setSession(next);
    return next;
  }

  /**
   * Стъпка 2 на реалния SAML2 вход — размяна на еднократния код от ACS redirect-а (виж EauthCallbackPage).
   * Връща {@code "LOGGED_IN"} (сесията е започната) или {@code "NEEDS_SIGNUP"} (самоличността е доказана, но няма
   * акаунт — билетът за регистрация се пази в sessionStorage, а state-ът остава за регистрацията).
   */
  const completeSamlLogin = useCallback(async (code) => {
    // state-ът е от sessionStorage на ТОЗИ таб (сложен от beginSamlLogin) — код, подхвърлен на чужд браузър
    // (login CSRF), няма съответен state тук и бекендът го отказва.
    const state = sessionStorage.getItem(SAML_STATE_KEY);
    if (!state) {
      throw new Error("Входът трябва да започне и да завърши в един и същ таб — опитайте отново от страницата за вход.");
    }
    let result;
    try {
      result = await api.post("/api/v1/auth/eauth/saml/exchange", { code, state });
    } catch (err) {
      sessionStorage.removeItem(SAML_STATE_KEY);
      throw err;
    }
    if (result.status === "NEEDS_SIGNUP") {
      sessionStorage.setItem(SAML_SIGNUP_TICKET_KEY, result.signupTicket);
      return "NEEDS_SIGNUP";
    }
    sessionStorage.removeItem(SAML_STATE_KEY);
    startSession(result.login);
    return "LOGGED_IN";
  }, []);

  // --- Регистрация след еАвт: самоличността е на сървъра (билет), клиентът не подава ЕГН/имена ---

  const hasSamlSignupTicket = useCallback(
    () => !!sessionStorage.getItem(SAML_SIGNUP_TICKET_KEY) && !!sessionStorage.getItem(SAML_STATE_KEY),
    []
  );

  function samlSignupBody(extra = {}) {
    return {
      ticket: sessionStorage.getItem(SAML_SIGNUP_TICKET_KEY),
      state: sessionStorage.getItem(SAML_STATE_KEY),
      ...extra,
    };
  }

  function clearSamlSignup() {
    sessionStorage.removeItem(SAML_SIGNUP_TICKET_KEY);
    sessionStorage.removeItem(SAML_STATE_KEY);
  }

  /** {personIdentifier, fullName} — имената са от ГРАО/МВР през RegiX (или резервно от еАвт), определя ги сървърът. */
  const samlSignupIdentity = useCallback(async () => {
    try {
      return await api.post("/api/v1/auth/eauth/saml/signup/identity", samlSignupBody());
    } catch (err) {
      clearSamlSignup();
      throw err;
    }
  }, []);

  const samlSignUpInterestRepresentative = useCallback(async ({ consentAccepted }) => {
    const response = await api.post("/api/v1/auth/eauth/saml/signup/interest-representative",
      samlSignupBody({ consentAccepted }));
    clearSamlSignup();
    return startSession(response);
  }, []);

  /** Чака одобрение от системния Администратор — без auto-login. */
  const samlSignUpInstitutionAdmin = useCallback(async (payload) => {
    const response = await api.post("/api/v1/auth/eauth/saml/signup/institution-admin", samlSignupBody(payload));
    clearSamlSignup();
    return response;
  }, []);

  /** Стъпка 1 на регистрацията — само идентификация + справка за имена, без потребител. */
  const identify = useCallback(async (credentialToken) => {
    return api.post("/api/v1/auth/eauth/identify", { credentialToken });
  }, []);

  /** Веднага активен потребител — auto-login след успешна регистрация. */
  const signUpInterestRepresentative = useCallback(async (payload) => {
    const response = await api.post("/api/v1/auth/eauth/signup/interest-representative", payload);
    setToken(response.token);
    const next = toSession(response);
    saveSession(next);
    setSession(next);
    return next;
  }, []);

  /** Чака одобрение от системния Администратор — без auto-login. */
  const signUpInstitutionAdmin = useCallback(async (payload) => {
    return api.post("/api/v1/auth/eauth/signup/institution-admin", payload);
  }, []);

  const logout = useCallback(() => {
    setToken(null);
    saveSession(null);
    setSession(null);
  }, []);

  // Автоматичен изход след 30 мин без активност + подновяване на сървърния токен (30-мин живот,
  // таван 8 ч) САМО при реална активност — не от фонови poll заявки. Сравняваме времеви марки на
  // кратък интервал, не един дълъг setTimeout: спящ лаптоп/заглушен таб иначе изпуска изтичането.
  useEffect(() => {
    if (!session) return undefined;
    let lastActivity = Date.now();
    let lastRefresh = Date.now();
    const markActive = () => {
      lastActivity = Date.now();
    };
    const events = ["pointerdown", "keydown", "wheel", "touchstart", "mousemove"];
    events.forEach((e) => window.addEventListener(e, markActive, { passive: true }));

    const expire = () => {
      sessionStorage.setItem(IDLE_LOGOUT_FLAG, "1");
      logout();
      window.location.assign("/login");
    };
    const timer = setInterval(async () => {
      const now = Date.now();
      if (now - lastActivity >= IDLE_LIMIT_MS) {
        expire();
      } else if (lastActivity > lastRefresh && now - lastRefresh >= REFRESH_EVERY_MS) {
        lastRefresh = now;
        try {
          const { token } = await api.post("/api/v1/auth/refresh", undefined, { auth: true, silent: true });
          setToken(token);
        } catch (err) {
          if (err.status === 401) expire();
        }
      }
    }, CHECK_EVERY_MS);

    return () => {
      clearInterval(timer);
      events.forEach((e) => window.removeEventListener(e, markActive));
    };
  }, [session, logout]);

  const value = useMemo(
    () => ({
      session,
      isAuthenticated: !!session,
      eauthMode,
      loadEauthMode,
      login,
      completeSamlLogin,
      hasSamlSignupTicket,
      samlSignupIdentity,
      samlSignUpInterestRepresentative,
      samlSignUpInstitutionAdmin,
      identify,
      signUpInterestRepresentative,
      signUpInstitutionAdmin,
      logout,
    }),
    [
      session, eauthMode, loadEauthMode, login, completeSamlLogin, hasSamlSignupTicket, samlSignupIdentity,
      samlSignUpInterestRepresentative, samlSignUpInstitutionAdmin, identify, signUpInterestRepresentative,
      signUpInstitutionAdmin, logout,
    ]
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
  INTEREST_REPRESENTATIVE: "Представител на интереси",
  LEGAL_REPRESENTATIVE: "Представител на интереси (юридическо лице)",
  AUTHORIZED_PERSON: "Упълномощено лице",
  INSTITUTION_ADMIN: "Администратор на институция по чл. 5",
  CALENDAR_USER: "Служител на орган по чл. 5",
};
