import { useEffect, useRef, useState } from "react";
import { useNavigate, useSearchParams } from "react-router-dom";
import { useAuth } from "../auth/AuthContext";
import FormError from "../components/FormError";

/**
 * Кацалната страница на реалния SAML2 вход — ACS хендлърът на backend-а (виж
 * {@code EauthSamlAuthenticationSuccessHandler}) пренасочва браузъра тук с {@code ?code=} (еднократен
 * код за размяна за JWT) или {@code ?error=} (неуспешна идентификация).
 */
export default function EauthCallbackPage() {
  const [searchParams] = useSearchParams();
  const { completeSamlLogin } = useAuth();
  const navigate = useNavigate();
  const [error, setError] = useState(searchParams.get("error"));
  const attempted = useRef(false);

  useEffect(() => {
    const code = searchParams.get("code");
    if (!code || attempted.current) return;
    attempted.current = true;
    completeSamlLogin(code)
      // NEEDS_SIGNUP: еАвт е доказал самоличността, но няма акаунт — продължаваме с регистрацията без нов вход
      .then((outcome) => navigate(outcome === "NEEDS_SIGNUP" ? "/signup" : "/account", { replace: true }))
      .catch((err) => setError(err.message));
  }, [searchParams, completeSamlLogin, navigate]);

  if (error) {
    return (
      <section className="narrow">
        <h1>Неуспешен вход</h1>
        <FormError>{error}</FormError>
        <p>
          <a href="/login">Обратно към вход</a>
        </p>
      </section>
    );
  }

  return (
    <section className="narrow">
      <h1>Оторизиране…</h1>
      <p>Моля, изчакайте — довършваме входа през еАвтентикация.</p>
    </section>
  );
}
