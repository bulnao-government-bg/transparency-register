import { useEffect, useState } from "react";
import FormError from "../components/FormError";
import { useSearchParams } from "react-router-dom";
import { reporting } from "../api/reporting";
import { formatDate, sofiaIsoDate } from "../utils/dateFormat";
import { formatDuration } from "../utils/formatDuration";
import DateInput from "../components/DateInput";
import DeadlineChip from "../components/DeadlineChip";
import { useAuthorityBodyName } from "../hooks/useAuthorityBodyName";

/** Датата преди {@code days} дни по софийско време ("YYYY-MM-DD") — както я смята сървърът. */
function isoDaysAgo(days) {
  const d = new Date();
  d.setDate(d.getDate() - days);
  return sofiaIsoDate(d.toISOString());
}

export default function ReportingPage() {
  const authorityBodyName = useAuthorityBodyName();
  // Периодът живее в URL — генериран отчет трябва да може да се bookmark-не/сподели
  // между служители с точно същите дати, не само с "последните 30 дни" по подразбиране.
  const [searchParams, setSearchParams] = useSearchParams();
  const [from, setFrom] = useState(searchParams.get("from") || isoDaysAgo(30));
  const [to, setTo] = useState(searchParams.get("to") || isoDaysAgo(0));
  const [statistics, setStatistics] = useState(null);
  const [reviewDeadlines, setReviewDeadlines] = useState([]);
  const [lateMeetings, setLateMeetings] = useState([]);
  const [contactCounts, setContactCounts] = useState([]);
  const [attendeesWithoutNumber, setAttendeesWithoutNumber] = useState([]);
  const [error, setError] = useState(null);
  const [loading, setLoading] = useState(false);

  function loadPeriodIndependent() {
    Promise.all([reporting.reviewDeadlines(), reporting.lateMeetings(), reporting.attendeesWithoutRegistrationNumber()])
      .then(([deadlines, late, attendees]) => {
        setReviewDeadlines(deadlines);
        setLateMeetings(late);
        setAttendeesWithoutNumber(attendees);
      })
      .catch((err) => setError(err.message));
  }

  useEffect(loadPeriodIndependent, []);

  async function loadForPeriod(e) {
    e?.preventDefault();
    if (!from || !to) {
      setError("Попълнете и двете дати.");
      return;
    }
    setLoading(true);
    setError(null);
    setSearchParams({ from, to }, { replace: true });
    try {
      const [stats, counts] = await Promise.all([
        reporting.statistics(from, to),
        reporting.contactCounts(from, to),
      ]);
      setStatistics(stats);
      setContactCounts(counts);
    } catch (err) {
      setError(err.message);
    } finally {
      setLoading(false);
    }
  }

  useEffect(() => {
    loadForPeriod();
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  return (
    <section>
      <h1>Отчетност</h1>

      <form className="search-form" onSubmit={loadForPeriod}>
        <label>
          От
          <DateInput value={from} onChange={setFrom} />
        </label>
        <label>
          До
          <DateInput value={to} onChange={setTo} />
        </label>
        <button type="submit" disabled={loading}>
          {loading ? "Зареждане…" : "Обнови"}
        </button>
      </form>

      {error && (
        <FormError>
          {error}
        </FormError>
      )}

      {statistics && (
        <div className="stats-grid">
          <div className="stat-box">
            <span className="stat-value">{statistics.submittedCount}</span>
            <span className="stat-label">Подадени</span>
          </div>
          <div className="stat-box">
            <span className="stat-value">{statistics.registeredCount}</span>
            <span className="stat-label">Вписани</span>
          </div>
          <div className="stat-box">
            <span className="stat-value">{statistics.deregisteredCount}</span>
            <span className="stat-label">Заличени</span>
          </div>
          <div className="stat-box">
            <span className="stat-value">{statistics.meetingsRecordedCount}</span>
            <span className="stat-label">Протоколирани срещи</span>
          </div>
        </div>
      )}

      <h2>Срокове по работния списък</h2>
      <div className="card">
      <table className="results-table">
        <thead>
          <tr>
            <th>Вид</th>
            <th>Партида</th>
            <th>Срок</th>
            <th>Остава</th>
          </tr>
        </thead>
        <tbody>
          {reviewDeadlines.length === 0 && (
            <tr>
              <td colSpan={4}>Няма активни срокове.</td>
            </tr>
          )}
          {reviewDeadlines.map((d) => (
            <tr key={d.registryRecordId + d.kind}>
              <td>{d.kind}</td>
              <td>{d.registryRecordId.substring(0, 8)}…</td>
              <td>{formatDate(d.deadline)}</td>
              <td>
                <DeadlineChip deadline={d.deadline} />
              </td>
            </tr>
          ))}
        </tbody>
      </table>
      </div>

      <h2>Просрочено вписани срещи (извън 3-дневния срок)</h2>
      <div className="card">
      <table className="results-table">
        <thead>
          <tr>
            <th>Номер</th>
            <th>Орган</th>
            <th>Дата на срещата</th>
            <th>Забавяне</th>
          </tr>
        </thead>
        <tbody>
          {lateMeetings.length === 0 && (
            <tr>
              <td colSpan={4}>Няма закъснели вписвания.</td>
            </tr>
          )}
          {lateMeetings.map((m) => (
            <tr key={m.meetingNumber}>
              <td>{m.meetingNumber}</td>
              <td>{authorityBodyName(m.authorityBodyCode)}</td>
              <td>{formatDate(m.meetingDate)}</td>
              <td>
                <span className="badge badge-warning">{formatDuration(m.delay)}</span>
              </td>
            </tr>
          ))}
        </tbody>
      </table>
      </div>

      <h2>Брой контакти по представител</h2>
      <div className="card">
      <table className="results-table">
        <thead>
          <tr>
            <th>Регистрационен номер</th>
            <th>Брой срещи</th>
          </tr>
        </thead>
        <tbody>
          {contactCounts.length === 0 && (
            <tr>
              <td colSpan={2}>Няма данни за периода.</td>
            </tr>
          )}
          {contactCounts.map((c) => (
            <tr key={c.registrationNumber}>
              <td className="mono">{c.registrationNumber}</td>
              <td className="mono">{c.meetingCount}</td>
            </tr>
          ))}
        </tbody>
      </table>
      </div>

      <h2>Присъствали без регистрационен номер</h2>
      <div className="card">
      <table className="results-table">
        <thead>
          <tr>
            <th>Имена</th>
            <th>Юридическо лице</th>
            <th>Среща</th>
            <th>Дата</th>
          </tr>
        </thead>
        <tbody>
          {attendeesWithoutNumber.length === 0 && (
            <tr>
              <td colSpan={4}>Няма записи.</td>
            </tr>
          )}
          {attendeesWithoutNumber.map((a, i) => (
            <tr key={i}>
              <td>{a.fullName}</td>
              <td>{a.legalEntityName || "—"}</td>
              <td>{a.meetingNumber}</td>
              <td>{formatDate(a.meetingDate)}</td>
            </tr>
          ))}
        </tbody>
      </table>
      </div>
    </section>
  );
}
