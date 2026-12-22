import { useEffect, useState } from "react";
import FormError from "../components/FormError";
import { Link, useLocation, useParams } from "react-router-dom";
import { publicPortal } from "../api/publicPortal";
import { formatDate } from "../utils/dateFormat";
import { useAuthorityBodyName } from "../hooks/useAuthorityBodyName";
import { useActTypeName } from "../hooks/useActTypeName";
import Icon from "../components/Icon";

/**
 * Детайл на протоколирана среща (`/calendar/meetings/:number`) — публичен изглед по
 * чл. 6 от Наредбата. Отделен екран от служебния `MeetingDetailPage` (различен
 * източник на данни, без е-поща на присъствалите, без действия).
 */
export default function PublicMeetingDetailPage() {
  const { number } = useParams();
  const [meeting, setMeeting] = useState(null);
  const [chain, setChain] = useState([]);
  const [error, setError] = useState(null);
  const [loading, setLoading] = useState(true);
  const authorityBodyName = useAuthorityBodyName();
  const actTypeName = useActTypeName();
  const backTo = useLocation().state;

  useEffect(() => {
    let cancelled = false;
    setLoading(true);
    setError(null);
    publicPortal
      .meetingByNumber(number)
      .then((m) => {
        if (cancelled) return;
        setMeeting(m);
        // Веригата по темата — за текста „среща N от M". Ако падне, показваме само връзката.
        return publicPortal
          .meetingChain(number)
          .then((c) => !cancelled && setChain(Array.isArray(c) ? c : []))
          .catch(() => {});
      })
      .catch((err) => !cancelled && setError(err.message))
      .finally(() => !cancelled && setLoading(false));
    return () => {
      cancelled = true;
    };
  }, [number]);

  if (loading) return <p>Зареждане…</p>;
  if (error || !meeting) {
    return (
      <FormError>
        {error || "Срещата не е намерена."}
      </FormError>
    );
  }

  const ordered = [...chain].sort((a, b) => String(a.meetingDate).localeCompare(String(b.meetingDate)));
  const position = ordered.findIndex((m) => m.meetingNumber === meeting.meetingNumber);
  const chainText =
    position >= 0 && ordered.length > 1 ? ` — среща ${position + 1} от ${ordered.length} по тази тема` : "";

  // От календара → към резултатите (с филтрите); от профил на РИ → към профила; директно → календарът.
  const backLabel = !backTo?.from
    ? "Календар за срещи"
    : backTo.fromLabel
      ? `Обратно към ${backTo.fromLabel}`
      : "Обратно към резултатите";

  return (
    <section className="public-meeting-detail">
      <p className="breadcrumb">
        {/* Обратно там, откъдето е отворена — календарът с филтрите или профилът на РИ. */}
        <Link to={backTo?.from || "/calendar"}>
          <Icon name="chevron" size={13} className="flip" />
          {backLabel}
        </Link>
      </p>

      <div className="detail-head">
        <div>
          <h1>Среща {meeting.meetingNumber}</h1>
          <span className="detail-regnum">
            <Icon name="building" size={15} />
            {authorityBodyName(meeting.authorityBodyCode)}
          </span>
        </div>
        <span className="badge-date">
          <Icon name="calendar" size={15} />
          {formatDate(meeting.meetingDate)}
        </span>
      </div>

      <div className="card detail-card">
        <h2>
          <Icon name="message" size={17} />
          Основни данни
        </h2>
        <dl className="detail-list">
          <dt>Тема на срещата</dt>
          <dd>{meeting.topic}</dd>
          {meeting.desiredImpact && (
            <>
              <dt>Желано въздействие</dt>
              <dd>{meeting.desiredImpact}</dd>
            </>
          )}
          {meeting.previousMeetingNumber && (
            <>
              <dt>Предходна среща</dt>
              <dd>
                <Link
                  to={`/calendar/meetings/${encodeURIComponent(meeting.previousMeetingNumber)}`}
                  state={backTo}
                >
                  {meeting.previousMeetingNumber}
                </Link>
                {chainText}
              </dd>
            </>
          )}
        </dl>
      </div>

      <div className="card detail-card">
        <h2>
          <Icon name="building" size={17} />
          Присъствали на срещата от страна на органите по чл. 5 от ЗППИ
        </h2>
        {(meeting.officialAttendees || []).length === 0 ? (
          <p className="muted">Няма вписани лица от органа.</p>
        ) : (
          <ul className="attendee-list">
            {meeting.officialAttendees.map((a, i) => (
              <li key={i}>
                <span className="avatar">
                  <Icon name="person" size={14} />
                </span>
                <span className="name">{a.fullName}</span>
                {a.position && <span className="sub">{a.position}</span>}
              </li>
            ))}
          </ul>
        )}
      </div>

      <div className="card detail-card">
        <h2>
          <Icon name="person" size={17} />
          Представители на интереси и други присъствали
        </h2>
        {(meeting.attendees || []).length === 0 ? (
          <p className="muted">Няма вписани представители на интереси.</p>
        ) : (
          <ul className="attendee-list">
            {meeting.attendees.map((a, i) => (
              <li key={i}>
                <span className="avatar">
                  <Icon name="person" size={14} />
                </span>
                <span className="name">
                  {a.fullName}
                  {a.legalEntityName ? `, ${a.legalEntityName}` : ""}
                </span>
                {a.registrationNumber && (
                  <span className="sub">
                    <Link to={`/registry/${encodeURIComponent(a.registrationNumber)}`}>
                      рег. № {a.registrationNumber}
                    </Link>
                  </span>
                )}
              </li>
            ))}
          </ul>
        )}
      </div>

      {(meeting.linkedDraftActs || []).length > 0 && (
        <div className="card detail-card">
          <h2>
            <Icon name="target" size={17} />
            Обвързани проекти на актове
          </h2>
          <div className="chip-list">
            {meeting.linkedDraftActs.map((d, i) => {
              const label = d.title || d.identifier || actTypeName(d.actType);
              return (
                <span className="chip" key={i}>
                  {d.publicationUrl ? (
                    <a href={d.publicationUrl} target="_blank" rel="noreferrer">
                      {label}
                    </a>
                  ) : (
                    label
                  )}
                  {d.linkedAt ? ` · обвързан на ${formatDate(d.linkedAt)}` : ""}
                </span>
              );
            })}
          </div>
        </div>
      )}
    </section>
  );
}
