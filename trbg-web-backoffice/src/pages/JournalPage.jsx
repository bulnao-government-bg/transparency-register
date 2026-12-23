import { Fragment, useEffect, useState } from "react";
import FormError from "../components/FormError";
import { useLocation, useSearchParams } from "react-router-dom";
import { journal } from "../api/journal";
import DateInput from "../components/DateInput";
import { sofiaDayRange } from "../utils/dateFormat";

const PAGE_SIZE = 25;

/**
 * Одитен журнал (М12, чл. 12 НОИИСРЕАУ) — административен екран за търсене из журнала
 * на действията + проверка дали е нарушена целостта му (SHA-256 хеш-верига, чл. 12,
 * ал. 1). Само ADMINISTRATOR (виж App.jsx/SecurityConfig) — журналът е доказателствен
 * материал, не оперативен инструмент за другите вътрешни роли.
 *
 * Филтрите, страницата и разгънатият запис живеят в URL — резултат от търсене трябва да
 * може да се bookmark-не/сподели между служители и да оцелее презареждане (форензичен
 * инструмент, не оперативен). Изключение е извършителят (ЕГН/ЛНЧ): само в състоянието на историята.
 */
export default function JournalPage() {
  const [searchParams, setSearchParams] = useSearchParams();
  const location = useLocation();
  const [eventTypes, setEventTypes] = useState([]);
  const [aggregateId, setAggregateId] = useState(searchParams.get("agg") || "");
  const [eventType, setEventType] = useState(searchParams.get("type") || "");
  const [actorIdentifier, setActorIdentifier] = useState(location.state?.actor || "");
  const [fromDate, setFromDate] = useState(searchParams.get("from") || "");
  const [toDate, setToDate] = useState(searchParams.get("to") || "");
  const [result, setResult] = useState({ items: [], totalCount: 0, page: 0, size: PAGE_SIZE });
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState(null);
  const expandedId = searchParams.get("exp") || null;
  const [integrityBusy, setIntegrityBusy] = useState(false);
  const [integrityReport, setIntegrityReport] = useState(null);

  useEffect(() => {
    journal.eventTypes().then(setEventTypes).catch(() => setEventTypes([]));
  }, []);

  function search(targetPage) {
    setLoading(true);
    setError(null);
    setSearchParams(
      (prev) => {
        const p = new URLSearchParams(prev);
        const setOrDelete = (key, val) => (val ? p.set(key, val) : p.delete(key));
        setOrDelete("agg", aggregateId.trim());
        setOrDelete("type", eventType);
        p.delete("actor");
        setOrDelete("from", fromDate);
        setOrDelete("to", toDate);
        if (targetPage) p.set("page", String(targetPage));
        else p.delete("page");
        p.delete("exp");
        return p;
      },
      { replace: true, state: { actor: actorIdentifier.trim() } }
    );
    journal
      .search({
        aggregateId: aggregateId.trim(),
        eventType,
        actorIdentifier: actorIdentifier.trim(),
        from: fromDate ? sofiaDayRange(fromDate)[0] : "",
        to: toDate ? sofiaDayRange(toDate)[1] : "",
        page: targetPage,
        size: PAGE_SIZE,
      })
      .then(setResult)
      .catch((err) => setError(err.message))
      .finally(() => setLoading(false));
  }

  // eslint-disable-next-line react-hooks/exhaustive-deps
  useEffect(() => search(Number(searchParams.get("page")) || 0), []);

  function handleSubmit(e) {
    e.preventDefault();
    search(0);
  }

  function setExpandedId(id) {
    setSearchParams(
      (prev) => {
        const p = new URLSearchParams(prev);
        if (id) p.set("exp", id);
        else p.delete("exp");
        return p;
      },
      { replace: true, state: location.state }
    );
  }

  async function handleVerifyIntegrity() {
    setIntegrityBusy(true);
    setIntegrityReport(null);
    setError(null);
    try {
      const report = await journal.verifyIntegrity();
      setIntegrityReport(report);
    } catch (err) {
      setError(err.message);
    } finally {
      setIntegrityBusy(false);
    }
  }

  const totalPages = Math.max(1, Math.ceil(result.totalCount / PAGE_SIZE));

  return (
    <section>
      <h1>Одитен журнал</h1>
      <p className="lead">
        Търсене в журнала на действията (чл. 12 НОИИСРЕАУ) — всеки запис е неизменим и свързан в
        SHA-256 верига с предходния запис на същия агрегат (партида, среща, потребител...).
      </p>

      <div className="toolbar">
        <button type="button" onClick={handleVerifyIntegrity} disabled={integrityBusy}>
          {integrityBusy ? "Проверка…" : "Провери целостта на журнала"}
        </button>
      </div>

      {integrityReport && (
        <p
          className={integrityReport.intact ? "notice" : "notice notice-warn"}
          role="status"
          aria-live="polite"
        >
          {integrityReport.intact
            ? `Целостта е потвърдена — проверени ${integrityReport.aggregatesChecked} вериги, всички непокътнати (${new Date(integrityReport.checkedAt).toLocaleString("bg-BG")}).`
            : `⚠ Открита нарушена цялост в ${integrityReport.corruptedAggregateIds.length} от ${integrityReport.aggregatesChecked} вериги: ${integrityReport.corruptedAggregateIds.join(", ")} (${new Date(integrityReport.checkedAt).toLocaleString("bg-BG")}).`}
        </p>
      )}

      {error && (
        <FormError>
          {error}
        </FormError>
      )}

      <form className="search-form" onSubmit={handleSubmit}>
        <input
          placeholder="Идентификатор на агрегат (партида/среща/...)"
          aria-label="Идентификатор на агрегат"
          value={aggregateId}
          onChange={(e) => setAggregateId(e.target.value)}
          spellCheck={false}
        />
        <input
          placeholder="Извършител (ЕГН/ЛНЧ или система)"
          aria-label="Извършител"
          value={actorIdentifier}
          onChange={(e) => setActorIdentifier(e.target.value)}
          spellCheck={false}
        />
        <select value={eventType} onChange={(e) => setEventType(e.target.value)} aria-label="Вид събитие">
          <option value="">Всички видове събития</option>
          {eventTypes.map((t) => (
            <option key={t} value={t}>
              {t}
            </option>
          ))}
        </select>
        <label>
          От
          <DateInput value={fromDate} onChange={setFromDate} />
        </label>
        <label>
          До
          <DateInput value={toDate} onChange={setToDate} />
        </label>
        <button type="submit" disabled={loading}>
          Търси
        </button>
      </form>

      {loading ? (
        <p>Зареждане…</p>
      ) : (
        <>
          <div className="card">
            <table className="results-table">
              <thead>
                <tr>
                  <th>Дата/час</th>
                  <th>Вид събитие</th>
                  <th>Агрегат</th>
                  <th>Извършител</th>
                  <th>Хеш</th>
                </tr>
              </thead>
              <tbody>
                {result.items.length === 0 && (
                  <tr>
                    <td colSpan={5}>Няма записи, отговарящи на филтъра.</td>
                  </tr>
                )}
                {result.items.map((item) => {
                  const isExpanded = expandedId === item.id;
                  return (
                  <Fragment key={item.id}>
                    <tr
                      className="clickable-row"
                      role="button"
                      tabIndex={0}
                      aria-expanded={isExpanded}
                      aria-label={`${isExpanded ? "Скрий" : "Покажи"} съдържанието на запис ${item.eventType} от ${new Date(item.occurredAt).toLocaleString("bg-BG")}`}
                      onClick={() => setExpandedId(isExpanded ? null : item.id)}
                      onKeyDown={(e) => {
                        if (e.target !== e.currentTarget) return;
                        if (e.key === "Enter" || e.key === " ") {
                          e.preventDefault();
                          setExpandedId(isExpanded ? null : item.id);
                        }
                      }}
                    >
                      <td className="mono">{new Date(item.occurredAt).toLocaleString("bg-BG")}</td>
                      <td>{item.eventType}</td>
                      <td className="mono" title={item.aggregateId}>
                        {item.aggregateId.substring(0, 8)}…
                      </td>
                      <td>{item.actor}</td>
                      <td className="mono" title={item.hash}>
                        {item.hash.substring(0, 12)}…
                      </td>
                    </tr>
                    {isExpanded && (
                      <tr>
                        <td colSpan={5}>
                          <pre style={{ whiteSpace: "pre-wrap", margin: 0, fontSize: "0.82rem" }}>
                            {formatPayload(item.payloadJson)}
                          </pre>
                        </td>
                      </tr>
                    )}
                  </Fragment>
                  );
                })}
              </tbody>
            </table>
          </div>
          <div className="row-actions">
            <button type="button" disabled={result.page === 0} onClick={() => search(result.page - 1)}>
              ← Предишна
            </button>
            <span>
              Страница {result.page + 1} от {totalPages} ({result.totalCount} записа)
            </span>
            <button type="button" disabled={result.page + 1 >= totalPages} onClick={() => search(result.page + 1)}>
              Следваща →
            </button>
          </div>
        </>
      )}
    </section>
  );
}

function formatPayload(payloadJson) {
  try {
    return JSON.stringify(JSON.parse(payloadJson), null, 2);
  } catch {
    return payloadJson;
  }
}
