/**
 * Съобщение за грешка във форма или заявка. Един-единствен компонент, за да носят
 * всички грешки еднаква ARIA семантика (`role="alert"` + `aria-live`) — четец на екран
 * съобщава грешката веднага, независимо коя страница я показва.
 */
export default function FormError({ children }) {
  return (
    <p className="error" role="alert" aria-live="assertive">
      {children}
    </p>
  );
}
