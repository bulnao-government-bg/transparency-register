import { useEffect, useState } from "react";
import FormError from "../components/FormError";
import { useLocation, useNavigate, useSearchParams } from "react-router-dom";
import { publicPortal } from "../api/publicPortal";
import { formatDate } from "../utils/dateFormat";
import Icon from "../components/Icon";
import NomenclatureCombobox from "../components/NomenclatureCombobox";
import DateInput from "../components/DateInput";
import Pagination from "../components/Pagination";

const PAGE_SIZE = 20;

/** Среща с обвързан проект на акт по чл. 11 — или деклариран подпис/номер от НС/ПОК. */
function isLinked(m) {
  return Boolean(
    m.linkedDraftActs?.length || m.nationalAssemblySignature || m.pokConsultationNumber,
  );
}

const SORTS = ["date", "dateAsc", "number", "topic"];

/**
 * Календар за срещи (`/calendar`). Органът и филтрите са в адреса (`?body=…&from=…&page=…`),
 * за да работят „Назад", презареждането и споделеният линк. Филтрите, подредбата и
 * страниците са на сървъра (`/api/v1/public/meetings/search`) — един орган има стотици срещи.
 */
export default function CalendarPage() {
  const [params, setParams] = useSearchParams();
  const body = params.get("body") || "";
  const filters = {
    from: params.get("from") || "",
    to: params.get("to") || "",
    topic: params.get("topic") || "",
    ri: params.get("ri") || "",
    linked: params.get("linked") || "",
  };
  const sort = SORTS.includes(params.get("sort")) ? params.get("sort") : "date";
  const page = Math.max(0, Number(params.get("page")) || 0);

  const [bodyInput, setBodyInput] = useState(body);
  const [result, setResult] = useState(null);
  const [error, setError] = useState(null);
  const [loading, setLoading] = useState(false);
  const navigate = useNavigate();
  const location = useLocation();

  const query = params.toString();
  useEffect(() => {
    setBodyInput(body);
    if (!body) {
      setResult(null);
      return;
    }
    let cancelled = false;
    // Текстовите полета се пишат в адреса при всеки клавиш — заявката тръгва след пауза.
    const timer = setTimeout(() => {
      setLoading(true);
      setError(null);
      publicPortal
        .searchMeetings({
          authorityBodyCode: body,
          from: filters.from,
          to: filters.to,
          topic: filters.topic,
          representative: filters.ri,
          linked: filters.linked === "yes" ? "true" : filters.linked === "no" ? "false" : "",
          sort,
          page,
          size: PAGE_SIZE,
        })
        .then((data) => !cancelled && setResult(data))
        .catch((err) => {
          if (cancelled) return;
          setError(err.message);
          setResult(null);
        })
        .finally(() => !cancelled && setLoading(false));
    }, 300);
    return () => {
      cancelled = true;
      clearTimeout(timer);
    };
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [query]);

  /** Промяна на филтър — заменя записа в историята и връща на първа страница. */
  function setFilter(key, value) {
    const next = new URLSearchParams(params);
    if (value) next.set(key, value);
    else next.delete(key);
    if (key !== "page") next.delete("page");
    setParams(next, { replace: true });
  }

  function handleSearch(e) {
    e.preventDefault();
    if (!bodyInput.trim() || bodyInput.trim() === body) return; // Enter във филтър не ги нулира
    setParams({ body: bodyInput.trim() });
  }

  const total = result?.totalElements ?? 0;
  const pageCount = result ? Math.ceil(total / (result.size || PAGE_SIZE)) : 0;
  const shown = result?.content || [];
  const hasFilters = Object.values(filters).some(Boolean);

  return (
    <section>
      <h1>Календар за срещи</h1>
      <p className="lead lead-wide">
        Протоколирани срещи между органите и лицата по чл. 5 от ЗППИ и представители на интереси.
      </p>

      {/* Един панел: орган, а след избор — филтрите на един ред (като „Допълнителни критерии"
          в разширеното търсене). Филтрите действат веднага, без бутон. */}
      <form className="panel stacked-form calendar-form" onSubmit={handleSearch}>
        <div className="calendar-body-row">
          <label>
            Институция по чл. 5 от ЗППИ
            <NomenclatureCombobox
              type="AREAOFINTEREST"
              value={bodyInput}
              onChange={setBodyInput}
              placeholder="Търсете орган по име…"
            />
          </label>
          <button type="submit" disabled={loading || !bodyInput.trim()}>
            <Icon name="search" size={16} />
            {loading ? "Търсене…" : "Търси"}
          </button>
        </div>

      {body && (result || hasFilters) && (
        <fieldset>
          <legend>
            Филтри
            {hasFilters && (
              <button
                type="button"
                className="link-button legend-action"
                onClick={() => setParams({ body, ...(params.get("sort") ? { sort } : {}) }, { replace: true })}
              >
                Изчисти филтрите
              </button>
            )}
          </legend>
          <div className="field-grid calendar-filters">
            <label>
              От дата
              <DateInput value={filters.from} onChange={(v) => setFilter("from", v)} />
            </label>
            <label>
              До дата
              <DateInput value={filters.to} onChange={(v) => setFilter("to", v)} />
            </label>
            <label>
              Тема
              <input
                type="text"
                placeholder="Част от темата"
                value={filters.topic}
                onChange={(e) => setFilter("topic", e.target.value)}
              />
            </label>
            <label>
              Представител на интереси
              <input
                type="text"
                placeholder="Име или рег. №"
                value={filters.ri}
                onChange={(e) => setFilter("ri", e.target.value)}
              />
            </label>
            <label>
              Проект на акт
              <select value={filters.linked} onChange={(e) => setFilter("linked", e.target.value)}>
                <option value="">Всички</option>
                <option value="yes">Обвързан</option>
                <option value="no">Няма</option>
              </select>
            </label>
          </div>
        </fieldset>
      )}
      </form>

      {error && <FormError>{error}</FormError>}

      {!body && (
        <div className="card empty-state">
          <Icon name="building" size={34} />
          Изберете орган по чл. 5 от ЗППИ, за да видите протоколираните срещи.
        </div>
      )}

      {result && total === 0 && (
        <div className="card empty-state">
          <Icon name="calendar" size={34} />
          {hasFilters ? "Няма срещи, които отговарят на филтрите." : "Няма протоколирани срещи за избрания орган."}
        </div>
      )}

      {result && total > 0 && (
        <>
          <div className="results-head">
            <span className="results-count" aria-live="polite">
              Намерени срещи: <b>{total}</b>
            </span>
            <label className="sort-select">
              Подреди по:
              <select value={sort} onChange={(e) => setFilter("sort", e.target.value)}>
                <option value="date">дата (най-новите първо)</option>
                <option value="dateAsc">дата (най-старите първо)</option>
                <option value="number">рег. номер</option>
                <option value="topic">тема</option>
              </select>
            </label>
          </div>
          <div className="card">
            <table className="results-table">
              <thead>
                <tr>
                  <th>Рег. номер</th>
                  <th>Дата</th>
                  <th>Тема</th>
                  <th>Участници</th>
                  <th>Проект на акт</th>
                </tr>
              </thead>
              <tbody>
                {shown.map((m) => {
                  const open = () =>
                    navigate(`/calendar/meetings/${encodeURIComponent(m.meetingNumber)}`, {
                      state: { from: location.pathname + location.search },
                    });
                  const linked = isLinked(m);
                  return (
                    <tr
                      key={m.meetingNumber}
                      className="clickable-row"
                      role="button"
                      tabIndex={0}
                      aria-label={`Отвори среща ${m.meetingNumber}`}
                      onClick={open}
                      onKeyDown={(e) => {
                        if (e.target !== e.currentTarget) return;
                        if (e.key === "Enter" || e.key === " ") {
                          e.preventDefault();
                          open();
                        }
                      }}
                    >
                      <td className="reg-number nowrap">
                        <span className="cell-with-icon">
                          <Icon name="calendar" size={15} />
                          {m.meetingNumber}
                        </span>
                      </td>
                      <td className="nowrap">{formatDate(m.meetingDate)}</td>
                      <td className="topic-cell">{m.topic}</td>
                      <td>
                        <span className="participants">
                          <Icon name="people" size={15} />
                          {(m.attendees || []).map((a) => a.fullName).join(", ") || "—"}
                        </span>
                      </td>
                      <td>
                        <span className={"badge " + (linked ? "badge-success" : "badge-neutral")}>
                          {linked ? "Обвързан" : "Няма"}
                        </span>
                      </td>
                    </tr>
                  );
                })}
              </tbody>
            </table>
            <Pagination page={page} pageCount={pageCount} onChange={(p) => setFilter("page", p ? String(p) : "")} />
          </div>
        </>
      )}
    </section>
  );
}
