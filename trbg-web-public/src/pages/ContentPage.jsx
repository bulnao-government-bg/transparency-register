import { useEffect, useState } from "react";
import FormError from "../components/FormError";
import { Link } from "react-router-dom";
import { contentPages } from "../api/contentPages";
import { renderMarkdown } from "../utils/markdown";
import { formatDate } from "../utils/dateFormat";

/**
 * Информационна страница със статично съдържание (Политика за достъпност,
 * Нормативна уредба, ЧЗВ и т.н.) — тялото е markdown, редактиран от администратор
 * през back-office, рендиран тук през renderMarkdown (marked + DOMPurify).
 */
export default function ContentPage({ slug }) {
  const [page, setPage] = useState(null);
  const [error, setError] = useState(null);
  const [loading, setLoading] = useState(true);

  useEffect(() => {
    let cancelled = false;
    setLoading(true);
    setError(null);
    setPage(null);
    contentPages
      .get(slug)
      .then((data) => !cancelled && setPage(data))
      .catch((err) => !cancelled && setError(err.message))
      .finally(() => !cancelled && setLoading(false));
    return () => {
      cancelled = true;
    };
  }, [slug]);

  if (loading) {
    return (
      <section className="content-page">
        <p>Зареждане…</p>
      </section>
    );
  }

  if (error || !page) {
    return (
      <section className="content-page">
        <FormError>
          {error || "Страницата не е намерена."}
        </FormError>
        <p>
          <Link to="/">Към началото</Link>
        </p>
      </section>
    );
  }

  return (
    <section className="content-page">
      <header className="content-page-head">
        <h1>{page.title}</h1>
        <p className="content-page-meta">Последна редакция: {formatDate(page.updatedAt)}</p>
      </header>
      <div
        className="content-body"
        // eslint-disable-next-line react/no-danger
        dangerouslySetInnerHTML={{ __html: renderMarkdown(page.bodyMarkdown) }}
      />
      <p className="content-page-back">
        <Link to="/">Към началото</Link>
      </p>
    </section>
  );
}
