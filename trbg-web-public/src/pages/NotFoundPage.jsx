import { Link } from "react-router-dom";

/** Показва се за всеки несъществуващ публичен адрес — вместо празна страница. */
export default function NotFoundPage() {
  return (
    <section>
      <h1>Страницата не е намерена</h1>
      <p className="lead">
        Адресът, който потърсихте, не съществува или е преместен.
      </p>
      <p>
        <Link to="/">Към началото</Link> · <Link to="/search">Справка в регистъра</Link>
      </p>
    </section>
  );
}
