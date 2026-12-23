import { Navigate, useNavigate } from "react-router-dom";
import { useAuth } from "../auth/AuthContext";
import EauthPanel from "../components/EauthPanel";

function LoginShell({ children }) {
  return (
    <div className="login-shell">
      <div className="login-brand">
        <img src="/logo_cropBG.jpg" alt="Сметна палата на Република България" />
        <span>Регистър за прозрачност — Back-office</span>
      </div>
      <section className="login-form">{children}</section>
    </div>
  );
}

export default function LoginPage() {
  const { login, certChecked, noAccess, certError, isAuthenticated, eauthMode, retryCert } = useAuth();
  const navigate = useNavigate();

  async function handleIdentify(credentialToken) {
    await login(credentialToken);
    navigate("/", { replace: true });
  }

  // Вече влезлите нямат работа тук (иначе /login показваше входния панел и при активна сесия).
  if (isAuthenticated) {
    return <Navigate to="/" replace />;
  }

  if (!certChecked || eauthMode === null) {
    return (
      <LoginShell>
        <p className="lead">Проверка на клиентския сертификат…</p>
      </LoginShell>
    );
  }

  if (noAccess) {
    return (
      <LoginShell>
        <h1>Нямате служебен достъп</h1>
        <p className="lead">
          Сертификатът Ви е валиден, но с този електронен подпис нямате достъп до вътрешния
          интерфейс на Регистъра за прозрачност. За достъп се обърнете към Администратора на
          Сметната палата.
        </p>
        <button type="button" onClick={retryCert}>Опитай пак</button>
      </LoginShell>
    );
  }

  if (certError) {
    return (
      <LoginShell>
        <h1>Входът не е възможен</h1>
        <p className="lead" role="alert">{certError}</p>
        <button type="button" onClick={retryCert}>Опитай пак</button>
      </LoginShell>
    );
  }

  if (eauthMode === "error") {
    return (
      <LoginShell>
        <h1>Входът не е достъпен</h1>
        <p className="lead" role="alert">Няма връзка със системата. Опитайте отново след малко.</p>
        <button type="button" onClick={retryCert}>Опитай пак</button>
      </LoginShell>
    );
  }

  // Реален деплой (зад шлюза): входът е САМО с квалифициран електронен подпис, проверен от шлюза.
  // Тук се стига, ако сертификатът не е стигнал/разпознат — dev панелът с ЕГН не работи (мок ендпойнтите са 404).
  if (eauthMode !== "mock") {
    return (
      <LoginShell>
        <h1>Back-office вход</h1>
        <p className="lead">
          Входът е само с квалифициран електронен подпис (КЕП). Поставете КЕП, изберете сертификата си при
          поискване и опитайте пак.
        </p>
        <button type="button" onClick={retryCert}>Опитай пак</button>
      </LoginShell>
    );
  }

  return (
    <LoginShell>
      <h1>Back-office вход</h1>
      <p className="lead">За длъжностни лица на Сметната палата.</p>
      <EauthPanel onSubmit={handleIdentify} buttonLabel="Влез с електронен подпис" />
    </LoginShell>
  );
}
