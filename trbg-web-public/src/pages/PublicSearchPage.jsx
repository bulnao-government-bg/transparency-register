import { useEffect, useState } from "react";
import FormError from "../components/FormError";
import { Link, useLocation, useNavigate, useSearchParams } from "react-router-dom";
import { publicPortal } from "../api/publicPortal";
import StatusBadge from "../components/StatusBadge";
import Pagination from "../components/Pagination";

const PAGE_SIZE = 20;

const ENTRY_TYPE_LABELS = {
  NATURAL_PERSON: "Физическо лице",
  LEGAL_ENTITY: "Юридическо лице",
};

const STATUS_LABELS = {
  REGISTERED: "Вписан",
  DEREGISTERED: "Заличен",
};

/** Бързо търсене. Заявката и страницата са в адреса (`/?q=…&page=…`) — „Назад" от партидата
 * връща резултатите. ponytail: страницирането е клиентско (резултатите се сливат от 1–3 заявки). */
export default function PublicSearchPage() {
  const [params, setParams] = useSearchParams();
  const urlQuery = params.get("q") || "";
  const page = Math.max(0, Number(params.get("page")) || 0);
  const [query, setQuery] = useState(urlQuery);
  const [results, setResults] = useState(null);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState(null);
  const navigate = useNavigate();
  const location = useLocation();

  useEffect(() => {
    setQuery(urlQuery);
    if (urlQuery) runSearch(urlQuery);
    else setResults(null);
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [urlQuery]);

  function handleSubmit(e) {
    e.preventDefault();
    const q = query.trim();
    if (!q) {
      setError("Въведете търсен текст.");
      setResults(null);
      return;
    }
    // Същата заявка не сменя адреса и ефектът не тръгва — напр. нов опит след грешка.
    if (q === urlQuery) runSearch(q);
    else setParams({ q });
  }

  async function runSearch(q) {
    setLoading(true);
    setError(null);
    try {
      // Бързо търсене — без избор на критерий: търси по име/наименование, а за
      // числова заявка проверява и за точен регистрационен номер и ЕИК.
      const calls = [publicPortal.searchByName(q)];
      if (/^\d+$/.test(q)) {
        calls.push(publicPortal.byRegistrationNumber(q));
        calls.push(publicPortal.byRegistrationCode(q));
      }
      const all = (await Promise.all(calls)).flat().filter(Boolean);
      const seen = new Set();
      const merged = all.filter(
        (r) => r.registrationNumber && !seen.has(r.registrationNumber) && seen.add(r.registrationNumber),
      );
      setResults(merged);
    } catch {
      setError("Търсенето не може да се изпълни в момента. Опитайте отново след малко.");
      setResults(null);
    } finally {
      setLoading(false);
    }
  }

  return (
    <section>
      <div className="hero">
        <span className="hero-eagle">
          <img src="/eagle_logo_400.png" alt="Знак на Сметната палата" />
        </span>
        <h1 className="hero-title">Регистър за прозрачност</h1>
        <form className="search-form hero-search" onSubmit={handleSubmit}>
          <input
            type="text"
            value={query}
            onChange={(e) => setQuery(e.target.value)}
            placeholder="Име, ЕИК или регистрационен номер…"
            aria-label="Търсене по име, ЕИК или регистрационен номер"
          />
          <button type="submit" disabled={loading}>
            {loading ? "Търсене…" : "Търси"}
          </button>
        </form>
      </div>

      <div className="hub-cards">
        <Link to="/search" className="hub-card hub-card-navy">
          <div className="hub-card-title">Справка в регистъра</div>
          <div className="hub-card-sub">
            Разширено търсене по име, ЕГН/ЛНЧ/ЕИК, сфера на дейност, област на интерес или проект на акт
          </div>
        </Link>
        <Link to="/calendar" className="hub-card hub-card-light">
          <div className="hub-card-title">Календар за срещи</div>
          <div className="hub-card-sub">Протоколирани срещи между органите по чл. 5 и представители на интереси</div>
        </Link>
        <Link to="/signup" className="hub-card hub-card-gold">
          <div className="hub-card-title">Регистрирай се</div>
          <div className="hub-card-sub">Впиши се като представител или администратор на институция по чл. 5 ЗППИ</div>
        </Link>
      </div>

      {loading && <p>Търсене...</p>}
      {error && (
        <FormError>
          {error}
        </FormError>
      )}

      {results && !loading && (
        <>
          <p className="lead">
            {results.length === 0
              ? "Няма намерени резултати."
              : `Намерени резултати: ${results.length}.`}{" "}
            <Link to={`/search?text=${encodeURIComponent(urlQuery)}`}>Уточни в разширеното търсене</Link>
          </p>
          {results.length > 0 && (
            <div className="card">
              <table className="results-table">
                <thead>
                  <tr>
                    <th>Рег. номер</th>
                    <th>Вид</th>
                    <th>Име/наименование</th>
                    <th>Възложител</th>
                    <th>Статус</th>
                  </tr>
                </thead>
                <tbody>
                  {results.slice(page * PAGE_SIZE, (page + 1) * PAGE_SIZE).map((r) => {
                    const open = () =>
                      navigate(`/registry/${encodeURIComponent(r.registrationNumber)}`, {
                        state: { from: location.pathname + location.search },
                      });
                    return (
                      <tr
                        key={r.registrationNumber}
                        className="clickable-row"
                        role="button"
                        tabIndex={0}
                        aria-label={`Отвори партида ${r.registrationNumber}`}
                        onClick={open}
                        onKeyDown={(e) => {
                          if (e.target !== e.currentTarget) return;
                          if (e.key === "Enter" || e.key === " ") {
                            e.preventDefault();
                            open();
                          }
                        }}
                      >
                        <td className="reg-number nowrap">{r.registrationNumber}</td>
                        <td>{ENTRY_TYPE_LABELS[r.entryType] || r.entryType}</td>
                        <td>{r.name}</td>
                        <td>
                          {r.principalName
                            ? `${r.principalName}${r.principalRegistrationCode ? ` (${r.principalRegistrationCode})` : ""}${r.principalCountry ? `, ${r.principalCountry}` : ""}`
                            : "—"}
                        </td>
                        <td>
                          <StatusBadge
                            label={STATUS_LABELS[r.status] || r.status}
                            tone={r.status === "REGISTERED" ? "success" : "neutral"}
                          />
                        </td>
                      </tr>
                    );
                  })}
                </tbody>
              </table>
              <Pagination
                page={page}
                pageCount={Math.ceil(results.length / PAGE_SIZE)}
                onChange={(p) => setParams(p ? { q: urlQuery, page: String(p) } : { q: urlQuery })}
              />
            </div>
          )}
        </>
      )}
    </section>
  );
}
