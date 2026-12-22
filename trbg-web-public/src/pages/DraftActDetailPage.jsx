import { useEffect, useMemo, useState } from "react";
import FormError from "../components/FormError";
import { Link, useParams } from "react-router-dom";
import { draftActs } from "../api/draftActs";
import { meetings } from "../api/meetings";
import { useAuth } from "../auth/AuthContext";
import { formatDate } from "../utils/dateFormat";
import { useActTypeName } from "../hooks/useActTypeName";
import { usePageHeader } from "../components/PageHeaderContext";

/** Търсене сред собствените срещи на институцията, изключвайки вече свързаните с този акт. */
function LinkMeetingPicker({ ownMeetings, alreadyLinked, onPick, busy }) {
  const [query, setQuery] = useState("");

  const matches = useMemo(() => {
    const q = query.trim().toLowerCase();
    if (!q) return [];
    return ownMeetings
      .filter((m) => !alreadyLinked.includes(m.meetingNumber))
      .filter((m) => [m.meetingNumber, m.topic].filter(Boolean).some((f) => f.toLowerCase().includes(q)))
      .slice(0, 20);
  }, [ownMeetings, alreadyLinked, query]);

  return (
    <>
      <input
        placeholder="Търси по номер или тема на среща..."
        value={query}
        onChange={(e) => setQuery(e.target.value)}
      />
      {matches.length > 0 && (
        <ul className="draft-act-matches">
          {matches.map((m) => (
            <li key={m.id}>
              <button type="button" disabled={busy} onClick={() => onPick(m.meetingNumber)}>
                <strong>{m.meetingNumber}</strong> — {formatDate(m.meetingDate)} — {m.topic}
              </button>
            </li>
          ))}
        </ul>
      )}
      {query.trim() && matches.length === 0 && <p>Няма съвпадения.</p>}
    </>
  );
}

export default function DraftActDetailPage() {
  const { id } = useParams();
  const { session } = useAuth();
  const [act, setAct] = useState(null);
  const [chain, setChain] = useState([]);
  const [ownMeetings, setOwnMeetings] = useState([]);
  const [error, setError] = useState(null);
  const [loading, setLoading] = useState(true);
  const [busy, setBusy] = useState(false);

  function refresh() {
    setLoading(true);
    draftActs
      .findById(id)
      .then((a) => {
        setAct(a);
        return Promise.all(a.linkedMeetingNumbers.map((n) => meetings.findByNumber(n).catch(() => null)));
      })
      .then((linkedMeetings) => setChain((linkedMeetings || []).filter(Boolean)))
      .catch((err) => setError(err.message))
      .finally(() => setLoading(false));
    meetings.list(session.authorityBodyCode).then(setOwnMeetings).catch(() => setOwnMeetings([]));
  }

  useEffect(refresh, [id]); // eslint-disable-line react-hooks/exhaustive-deps

  async function linkMeeting(meetingNumber) {
    setBusy(true);
    setError(null);
    try {
      await draftActs.linkMeeting(id, meetingNumber);
      refresh();
    } catch (err) {
      setError(err.message);
    } finally {
      setBusy(false);
    }
  }

  async function unlinkMeeting(meetingNumber) {
    if (!window.confirm(`Да разкача ли среща ${meetingNumber} от този проект на акт? Действието се записва в одитния журнал.`)) {
      return;
    }
    setBusy(true);
    setError(null);
    try {
      await draftActs.unlinkMeeting(id, meetingNumber);
      refresh();
    } catch (err) {
      setError(err.message);
    } finally {
      setBusy(false);
    }
  }

  if (loading) {
    return (
      <section className="narrow">
        <p>Зареждане...</p>
      </section>
    );
  }

  if (error && !act) {
    return (
      <section className="narrow">
        <FormError>{error}</FormError>
        <Link to="/account/draft-acts">Обратно към проектите на актове</Link>
      </section>
    );
  }

  return <DraftActDetailContent act={act} chain={chain} ownMeetings={ownMeetings} busy={busy} error={error}
    linkMeeting={linkMeeting} unlinkMeeting={unlinkMeeting} authorityBodyCode={session.authorityBodyCode} />;
}

function DraftActDetailContent({ act, chain, ownMeetings, busy, error, linkMeeting, unlinkMeeting, authorityBodyCode }) {
  const actTypeName = useActTypeName();
  usePageHeader(act.title || act.identifier, "Проект на акт по чл. 3, ал. 1 ЗППИ");
  return (
    <section>
      <p className="lead">
        Вид: {actTypeName(act.actType)}.{" "}
        {act.identifier && <>Идентификатор: {act.identifier}. </>}
        <a href={act.publicationUrl} target="_blank" rel="noreferrer">
          Отвори публикацията ↗
        </a>
      </p>

      {error && <FormError>{error}</FormError>}

      <h2>Законодателен отпечатък — верига от срещи</h2>
      {chain.length === 0 ? (
        <p>Все още няма свързани срещи.</p>
      ) : (
        <ul className="chain-list">
          {chain.map((m) => (
            <li key={m.id} className="chain-item">
              <div className="t">
                <Link to={`/account/meetings/${m.id}`}>{m.meetingNumber}</Link> · {formatDate(m.meetingDate)}
              </div>
              <div className="s">{m.topic}</div>
              {m.authorityBodyCode === authorityBodyCode && (
                <button type="button" className="remove-row" disabled={busy} onClick={() => unlinkMeeting(m.meetingNumber)}>
                  Разкачи
                </button>
              )}
            </li>
          ))}
        </ul>
      )}

      <h2>Свържи среща</h2>
      <p className="lead">
        Търсене сред срещите на Вашата институция — изберете тази, чиято тема е станала част от съдържанието на този
        проект.
      </p>
      <LinkMeetingPicker
        ownMeetings={ownMeetings}
        alreadyLinked={act.linkedMeetingNumbers}
        onPick={linkMeeting}
        busy={busy}
      />

      <p className="row-actions" style={{ marginTop: "1.5rem" }}>
        <Link to="/account/draft-acts">Обратно към проектите на актове</Link>
      </p>
    </section>
  );
}
