import FormError from "./FormError";
import { useAuth } from "../auth/AuthContext";

/** Начинът на вход не можа да се прочете от сървъра — нов опит, вместо да се показва пробният панел. */
export default function LoginUnavailable() {
  const { loadEauthMode } = useAuth();
  return (
    <>
      <FormError>Входът не е достъпен в момента. Опитайте отново след малко.</FormError>
      <button type="button" onClick={loadEauthMode}>
        Опитай отново
      </button>
    </>
  );
}
