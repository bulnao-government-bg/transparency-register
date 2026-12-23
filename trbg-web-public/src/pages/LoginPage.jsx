import { useEffect, useState } from "react";
import { Link, useLocation, useNavigate } from "react-router-dom";
import { beginSamlLogin, IDLE_LOGOUT_FLAG, useAuth } from "../auth/AuthContext";
import EauthPanel from "../components/EauthPanel";
import LoginUnavailable from "../components/LoginUnavailable";

export default function LoginPage() {
  const { login, eauthMode } = useAuth();
  const navigate = useNavigate();
  const location = useLocation();
  // Четем флага в инициализатора и го чистим в effect (не в инициализатора — StrictMode го вика два пъти).
  const [idleLoggedOut] = useState(() => sessionStorage.getItem(IDLE_LOGOUT_FLAG) === "1");
  useEffect(() => {
    sessionStorage.removeItem(IDLE_LOGOUT_FLAG);
  }, []);

  async function handleIdentify(credentialToken) {
    await login(credentialToken);
    const redirectTo = location.state?.from?.pathname || "/account";
    navigate(redirectTo, { replace: true });
  }

  return (
    <section className="narrow">
      <h1>Вход</h1>
      {idleLoggedOut && (
        <p className="notice notice-info">Сесията изтече след 30 минути без активност — влезте отново.</p>
      )}
      {location.state?.pendingApproval && (
        <p className="notice notice-info">
          Заявката е приета. Потребителят ще стане активен след одобрение от Администратора на Сметната палата —
          опитайте вход по-късно.
        </p>
      )}
      {location.state?.justRegistered && <p className="notice">Регистрацията е успешна — можете да влезете.</p>}
      {eauthMode === "error" && <LoginUnavailable />}
      {eauthMode === "saml" ? (
        <a
          className="button-link"
          href="/saml2/authenticate/eauth"
          onClick={(e) => {
            e.preventDefault();
            beginSamlLogin();
          }}
        >
          Влез с еАвтентикация
        </a>
      ) : (
        eauthMode === "mock" && <EauthPanel onSubmit={handleIdentify} buttonLabel="Влез с електронен подпис" />
      )}
      <p>
        Нямате потребител? <Link to="/signup">Регистрирайте се</Link>
      </p>
    </section>
  );
}
