import { useActionState, useState } from "react";
import FormError from "./FormError";
import { maskEgn } from "../utils/egnMask";

/**
 * "dev mock" панел за eAuth идентификация (виж backend
 * {@code IdentityProviderPort}/{@code MockIdentityProviderAdapter}) — вместо
 * реално да минава през квалифициран електронен подпис, потребителят
 * въвежда ЕГН/ЛНЧ директно. Собствено копие за back-office-а —
 * {@code trbg-web-backoffice} е отделен деплоймънт, не споделя код с
 * {@code trbg-web-public} (виж {@code SecurityConfig} javadoc).
 */
export default function EauthPanel({ onSubmit, buttonLabel = "Оторизирай през електронен подпис" }) {
  const [credentialToken, setCredentialToken] = useState("");
  const [error, formAction, submitting] = useActionState(async () => {
    try {
      await onSubmit(credentialToken.trim());
      return null;
    } catch (err) {
      return err.message;
    }
  }, null);

  return (
    <form className="stacked-form" action={formAction}>
      <p className="notice">
        DEV РЕЖИМ — симулация на eAuth (ниво "високо", ел. подпис). Въведете ЕГН/ЛНЧ вместо реално да минавате
        през идентификация с квалифициран електронен подпис.
      </p>
      <label>
        ЕГН/ЛНЧ
        <input
          value={credentialToken}
          onChange={(e) => setCredentialToken(maskEgn(e.target.value))}
          inputMode="numeric"
          pattern="\d{10}"
          required
          maxLength={10}
          spellCheck={false}
        />
      </label>
      {error && (
        <FormError>
          {error}
        </FormError>
      )}
      <button type="submit" disabled={submitting}>
        {submitting ? "Оторизиране…" : buttonLabel}
      </button>
    </form>
  );
}
