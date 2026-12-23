import { useEffect, useState } from "react";
import FormError from "../components/FormError";
import { Link, useNavigate } from "react-router-dom";
import { beginSamlLogin, useAuth } from "../auth/AuthContext";
import EauthPanel from "../components/EauthPanel";
import LoginUnavailable from "../components/LoginUnavailable";
import NomenclatureSelect from "../components/NomenclatureSelect";
import { fileToBase64 } from "../utils/fileToBase64";

const ROLE_OPTIONS = [
  {
    value: "INTEREST_REPRESENTATIVE",
    label: "Представител на интереси",
    description:
      "Идентифицирате се през електронен подпис, потвърждавате, че сте запознати с реда за вписване, и влизате направо в профила " +
      "си. Самото вписване в регистъра по ЗППИ е отделна стъпка след входа.",
  },
  {
    value: "INSTITUTION_ADMIN",
    label: "Администратор на институция по чл. 5",
    description:
      "Идентифицирате се през електронен подпис, избирате институцията, която представлявате, и прикачвате " +
      "сканирана заповед за упълномощаване от органа. Заявката се разглежда от системния Администратор на " +
      "Сметната палата, преди потребителят да стане активен.",
  },
];

const CONSENT_PARAGRAPHS = [
  "Декларирам, че съм запознат(а) с реда за вписване в Регистъра за прозрачност по Закона за прозрачност при представителство на интереси (ЗППИ) и Наредба № Н-1 от 8 юли 2026г. за Регистъра за прозрачност.",
  "Информиран(а) съм, че предоставените от мен данни се обработват от Сметната палата за изпълнение на законовите ѝ задължения по ЗППИ и Наредба № Н-1 от 8 юли 2026г. за Регистъра за прозрачност при спазване на изискванията за защита на личните данни.",
  "Информиран(а) съм, че Регистърът за прозрачност е публичен и след вписването ми регистрационният номер, имената/наименованието на ЮЛ и посочените сфери на дейност и области на интерес стават публично достъпни, включително за органите и лицата по чл. 5 от ЗППИ - за целите на информиране относно подготвяни проекти на нормативни актове и отправяне на покани за участие в работни групи, срещи и други форуми (чл. 17, ал. 1, т. 1–2 от ЗППИ). Декларираната от мен е-поща за кореспонденция не е публична и е достъпна за органите и лицата по чл. 5 от ЗППИ, които съм посочил(а) като области на интерес, само за същите цели.",
];

// Ролята се пази през пълната навигация към еАвт и обратно (sessionStorage на същия таб).
const ROLE_KEY = "trbg_signup_role";

export default function SignupPage() {
  const {
    eauthMode, identify, signUpInterestRepresentative, signUpInstitutionAdmin,
    hasSamlSignupTicket, samlSignupIdentity, samlSignUpInterestRepresentative, samlSignUpInstitutionAdmin,
  } = useAuth();
  const navigate = useNavigate();
  const saml = eauthMode === "saml";

  const [role, setRole] = useState(() => sessionStorage.getItem(ROLE_KEY) || ROLE_OPTIONS[0].value);
  const [identity, setIdentity] = useState(null); // {personIdentifier, fullName}
  const [consentAccepted, setConsentAccepted] = useState(false);
  const [authorityBodyCode, setAuthorityBodyCode] = useState("");
  const [authorizationDocument, setAuthorizationDocument] = useState(null);
  const [email, setEmail] = useState("");
  const [error, setError] = useState(null);
  const [submitting, setSubmitting] = useState(false);

  async function handleIdentify(credentialToken) {
    const result = await identify(credentialToken);
    setIdentity(result);
  }

  // saml: след еАвт връщане с билет → сървърът казва кой е (ЕГН от еАвт, имена от ГРАО/МВР през RegiX).
  const [identityLoading, setIdentityLoading] = useState(false);
  useEffect(() => {
    if (!saml || !hasSamlSignupTicket()) return;
    let cancelled = false;
    setIdentityLoading(true);
    samlSignupIdentity()
      .then((result) => !cancelled && setIdentity(result))
      .catch((err) => !cancelled && setError(err.message))
      .finally(() => !cancelled && setIdentityLoading(false));
    return () => {
      cancelled = true;
    };
  }, [saml, hasSamlSignupTicket, samlSignupIdentity]);

  function startSamlSignup() {
    sessionStorage.setItem(ROLE_KEY, role);
    beginSamlLogin();
  }

  async function handleInterestRepresentativeSubmit(e) {
    e.preventDefault();
    if (!consentAccepted) {
      setError("Трябва да потвърдите, че сте запознати с реда за вписване.");
      return;
    }
    setSubmitting(true);
    setError(null);
    try {
      if (saml) {
        await samlSignUpInterestRepresentative({ consentAccepted });
      } else {
        await signUpInterestRepresentative({
          personIdentifier: identity.personIdentifier,
          fullName: identity.fullName,
          consentAccepted,
        });
      }
      sessionStorage.removeItem(ROLE_KEY);
      navigate("/account");
    } catch (err) {
      setError(err.message);
    } finally {
      setSubmitting(false);
    }
  }

  async function handleInstitutionAdminSubmit(e) {
    e.preventDefault();
    if (!authorityBodyCode) {
      setError("Изберете институция.");
      return;
    }
    if (!authorizationDocument) {
      setError("Прикачете заповедта за упълномощаване (PDF).");
      return;
    }
    if (!email) {
      setError("Въведете е-поща за връзка.");
      return;
    }
    setSubmitting(true);
    setError(null);
    try {
      const authorizationDocumentBase64 = await fileToBase64(authorizationDocument);
      if (saml) {
        await samlSignUpInstitutionAdmin({ authorityBodyCode, authorizationDocumentBase64, email });
      } else {
        await signUpInstitutionAdmin({
          personIdentifier: identity.personIdentifier,
          fullName: identity.fullName,
          authorityBodyCode,
          authorizationDocumentBase64,
          email,
        });
      }
      sessionStorage.removeItem(ROLE_KEY);
      navigate("/login", { state: { pendingApproval: true } });
    } catch (err) {
      setError(err.message);
    } finally {
      setSubmitting(false);
    }
  }

  // Показва се и след идентификацията: при вход с еАвт без акаунт потребителят идва тук с готова самоличност.
  const roleChoice = (
    <form className="stacked-form">
      {ROLE_OPTIONS.map((option) => (
        <label key={option.value} className="checkbox">
          <input
            type="radio"
            name="role"
            value={option.value}
            checked={role === option.value}
            onChange={() => {
              setRole(option.value);
              setError(null);
            }}
          />
          <span>
            <strong>{option.label}</strong>
            <br />
            {option.description}
          </span>
        </label>
      ))}
    </form>
  );

  return (
    <section className="narrow">
      <h1>Регистрация на потребител</h1>

      {!identity && identityLoading && <p>Установяване на самоличността от регистъра…</p>}

      {eauthMode === "error" && <LoginUnavailable />}

      {!identity && !identityLoading && (saml || eauthMode === "mock") && (
        <>
          <p className="lead">
            Тук се създава потребител за вход в системата. Изберете роля, след което потвърдете самоличността си
            през електронен подпис.
          </p>
          {roleChoice}
          {error && <FormError>{error}</FormError>}
          {saml ? (
            <button type="button" onClick={startSamlSignup}>
              Продължи с еАвтентикация
            </button>
          ) : (
            <EauthPanel onSubmit={handleIdentify} />
          )}
        </>
      )}

      {identity && roleChoice}

      {identity && role === "INTEREST_REPRESENTATIVE" && (
        <form className="stacked-form" onSubmit={handleInterestRepresentativeSubmit}>
          <p className="notice">
            Здравейте, <strong>{identity.fullName}</strong> (ЕГН/ЛНЧ {identity.personIdentifier}).
          </p>
          <fieldset>
            <legend>Информация за вписването и обработването на лични данни</legend>
            {CONSENT_PARAGRAPHS.map((text) => (
              <p key={text}>{text}</p>
            ))}
            <label className="checkbox">
              <input
                type="checkbox"
                checked={consentAccepted}
                onChange={(e) => setConsentAccepted(e.target.checked)}
              />
              Запознат(а) съм
            </label>
          </fieldset>
          {error && (
            <FormError>
              {error}
            </FormError>
          )}
          <button type="submit" disabled={submitting || !consentAccepted}>
            {submitting ? "Регистрация..." : "Продължи към моя профил"}
          </button>
        </form>
      )}

      {identity && role === "INSTITUTION_ADMIN" && (
        <form className="stacked-form" onSubmit={handleInstitutionAdminSubmit}>
          <p className="notice">
            Здравейте, <strong>{identity.fullName}</strong> (ЕГН/ЛНЧ {identity.personIdentifier}).
          </p>
          <label>
            Институция (орган по чл. 5)
            <NomenclatureSelect type="AREAOFINTEREST" value={authorityBodyCode} onChange={setAuthorityBodyCode} required />
          </label>
          <label>
            Е-поща за връзка
            <input
              type="email"
              value={email}
              onChange={(e) => setEmail(e.target.value)}
              aria-describedby="email-hint"
              required
            />
          </label>
          <p id="email-hint" className="hint">
            Ползва се само за да Ви уведомим за решението по заявката (одобрение/отказ).
          </p>
          <label>
            Заповед за упълномощаване от органа по чл. 5 (PDF)
            <input
              type="file"
              accept="application/pdf"
              onChange={(e) => setAuthorizationDocument(e.target.files[0])}
              aria-describedby="authorization-document-hint"
              required
            />
          </label>
          <p id="authorization-document-hint" className="hint">
            Позволен формат: PDF.
          </p>
          {error && (
            <FormError>
              {error}
            </FormError>
          )}
          <button type="submit" disabled={submitting}>
            {submitting ? "Подаване..." : "Подай"}
          </button>
        </form>
      )}

      <p>
        Вече имате потребител? <Link to="/login">Вход</Link>
      </p>
    </section>
  );
}
