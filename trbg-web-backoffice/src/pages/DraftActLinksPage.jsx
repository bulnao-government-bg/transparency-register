import { useEffect, useMemo, useState } from "react";
import { draftActs } from "../api/draftActs";
import { useNomenclature } from "../hooks/useNomenclature";
import { formatDate } from "../utils/dateFormat";
import { daysUntil, deadlineAfter } from "../utils/deadline";
import FormError from "../components/FormError";
import ConfirmModal from "../components/ConfirmModal";

const UNLINK_WINDOW_DAYS = 3;

/**
 * Администраторски екран — разкачане на среща от проект на акт (чл. 11 от Наредбата).
 * Оправомощените лица на органите по чл. 5 разкачат сами до 3 дни от свързването; след
 * този срок само ADMINISTRATOR (виж DraftActService#unlink). Тук показваме всички
 * връзки проект↔среща с момента на свързване и дали са извън прозореца.
 */
export default function DraftActLinksPage() {
  const [acts, setActs] = useState([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState(null);
  const [query, setQuery] = useState("");
  const [busy, setBusy] = useState(false);
  const [confirm, setConfirm] = useState(null); // { actId, actLabel, meetingNumber }
  const { items: actTypes } = useNomenclature("ACTTYPE");

  const actTypeName = useMemo(() => {
    const byCode = new Map(actTypes.map((t) => [t.code, t.name]));
    return (code) => byCode.get(code) || code;
  }, [actTypes]);

  function load() {
    setLoading(true);
    draftActs
      .listAll()
      .then(setActs)
      .catch((err) => setError(err.message))
      .finally(() => setLoading(false));
  }

  useEffect(load, []);

  // Плосък списък (проект, свързана среща) — точно това, което админът търси, за да махне
  // конкретна грешна връзка.
  const rows = useMemo(() => {
    const flat = [];
    for (const a of acts) {
      const label = a.title || a.identifier || a.id;
      for (const link of a.linkedMeetings || []) {
        flat.push({
          actId: a.id,
          actType: a.actType,
          identifier: a.identifier,
          actLabel: label,
          meetingNumber: link.meetingNumber,
          linkedAt: link.linkedAt,
        });
      }
    }
    const q = query.trim().toLowerCase();
    if (!q) return flat;
    return flat.filter((r) =>
      [r.actLabel, r.identifier, r.meetingNumber].filter(Boolean).some((s) => s.toLowerCase().includes(q))
    );
  }, [acts, query]);

  function outsideWindow(linkedAt) {
    if (!linkedAt) return false;
    return daysUntil(deadlineAfter(linkedAt, UNLINK_WINDOW_DAYS)) < 0;
  }

  async function doUnlink() {
    setBusy(true);
    setError(null);
    try {
      await draftActs.unlinkMeeting(confirm.actId, confirm.meetingNumber);
      setConfirm(null);
      load();
    } catch (err) {
      setError(err.message);
    } finally {
      setBusy(false);
    }
  }

  return (
    <section>
      <h1>Проекти на актове</h1>
      <p className="lead">
        Връзки проект на акт ↔ среща по чл. 11 от Наредбата. Оправомощените лица разкачат
        сами до края на третия ден от свързването (ако е събота или неделя — до края на понеделника); след
        срока — само оттук.
      </p>

      <div className="toolbar">
        <div className="search-wrap">
          <span className="ic" aria-hidden="true">🔎</span>
          <input
            value={query}
            onChange={(e) => setQuery(e.target.value)}
            placeholder="Търси по проект, идентификатор или № на среща…"
            aria-label="Търсене на връзки"
          />
        </div>
      </div>

      {error && <FormError>{error}</FormError>}
      {loading ? (
        <p>Зареждане…</p>
      ) : (
        <div className="card">
          <table className="results-table">
            <thead>
              <tr>
                <th>Проект на акт</th>
                <th>Среща</th>
                <th>Свързан на</th>
                <th>Прозорец</th>
                <th>Действие</th>
              </tr>
            </thead>
            <tbody>
              {rows.length === 0 && (
                <tr>
                  <td colSpan={5}>Няма връзки, отговарящи на търсенето.</td>
                </tr>
              )}
              {rows.map((r) => (
                <tr key={`${r.actId}-${r.meetingNumber}`}>
                  <td>
                    {actTypeName(r.actType)}
                    {r.identifier ? ` (${r.identifier})` : ""}
                    <div className="muted" style={{ fontSize: "0.8rem" }}>{r.actLabel}</div>
                  </td>
                  <td className="mono">{r.meetingNumber}</td>
                  <td>{r.linkedAt ? formatDate(r.linkedAt) : "—"}</td>
                  <td>
                    {r.linkedAt
                      ? outsideWindow(r.linkedAt)
                        ? "извън 3-дневния срок"
                        : "в срока"
                      : "неизвестен"}
                  </td>
                  <td>
                    <button
                      type="button"
                      className="button-danger"
                      disabled={busy}
                      onClick={() =>
                        setConfirm({ actId: r.actId, actLabel: r.actLabel, meetingNumber: r.meetingNumber })
                      }
                    >
                      Разкачи
                    </button>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}

      <ConfirmModal
        open={Boolean(confirm)}
        title="Разкачване на среща от проект на акт"
        message={
          confirm
            ? `Среща ${confirm.meetingNumber} ще бъде разкачена от „${confirm.actLabel}". Действието се записва в одитния журнал.`
            : ""
        }
        confirmLabel="Разкачи"
        danger
        busy={busy}
        onCancel={() => setConfirm(null)}
        onConfirm={doUnlink}
      />
    </section>
  );
}
