import { Link, useParams } from "react-router-dom";
import FormError from "../components/FormError";
import { useEffect, useState } from "react";
import { meetings } from "../api/meetings";
import { formatDate } from "../utils/dateFormat";
import { useAuth } from "../auth/AuthContext";
import { useAuthorityBodyName } from "../hooks/useAuthorityBodyName";
import { useActTypeName } from "../hooks/useActTypeName";
import DeadlineChip from "../components/DeadlineChip";
import { meetingCorrectionDeadline } from "../utils/deadline";
import { usePageHeader } from "../components/PageHeaderContext";

/** Обвързването на срещата с проект на акт (М05, чл. 11 от Наредбата) се управлява изцяло от
 * "Проекти на актове" (DraftActsPage) / drawer-а в MeetingsPage — не се дублира тук. */
export default function MeetingDetailPage() {
  const { id } = useParams();
  const { session } = useAuth();
  // И двете институционални роли протоколират/редактират срещи наравно
  // (виж SecurityConfig.MEETING_WRITE_ROLES).
  const canRecord =
    session.role === "CALENDAR_USER" ||
    session.role === "INSTITUTION_ADMIN";
  const authorityBodyName = useAuthorityBodyName();
  const actTypeName = useActTypeName();
  const [meeting, setMeeting] = useState(null);
  const [error, setError] = useState(null);
  const [loading, setLoading] = useState(true);

  useEffect(() => {
    meetings
      .findById(id)
      .then(setMeeting)
      .catch((err) => setError(err.message))
      .finally(() => setLoading(false));
  }, [id]);

  if (loading) {
    return (
      <section className="narrow">
        <p>Зареждане…</p>
      </section>
    );
  }

  if (error || !meeting) {
    return (
      <section className="narrow">
        <FormError>
          {error || "Срещата не е намерена."}
        </FormError>
        <Link to="/account/meetings">Обратно към списъка</Link>
      </section>
    );
  }

  const actId = meeting.nationalAssemblySignature || meeting.pokConsultationNumber;
  const hasAct = meeting.actType || actId || meeting.actLink || meeting.actDescription;

  return (
    <MeetingDetailContent
      meeting={meeting}
      actId={actId}
      hasAct={hasAct}
      authorityBodyName={authorityBodyName}
      actTypeName={actTypeName}
      canRecord={canRecord}
    />
  );
}

function MeetingDetailContent({ meeting, actId, hasAct, authorityBodyName, actTypeName, canRecord }) {
  usePageHeader(`Среща ${meeting.meetingNumber}`, formatDate(meeting.meetingDate));
  return (
    <section className="narrow">
      {canRecord && meeting.registeredAt && (
        <p className="lead">
          Срок за корекция:{" "}
          <DeadlineChip deadline={meetingCorrectionDeadline(meeting.registeredAt)} />
        </p>
      )}

      <div className="detail-card">
        <h2>Основни данни</h2>
        <dl className="detail-list">
          <dt>Орган по чл. 5</dt>
          <dd>{authorityBodyName(meeting.authorityBodyCode)}</dd>

          <dt>Дата на срещата</dt>
          <dd>{formatDate(meeting.meetingDate)}</dd>

          <dt>Тема</dt>
          <dd>{meeting.topic}</dd>

          {meeting.desiredImpact && (
            <>
              <dt>Желано въздействие</dt>
              <dd>{meeting.desiredImpact}</dd>
            </>
          )}

          {meeting.previousMeetingNumber && (
            <>
              <dt>Номер на предходна среща по същия въпрос</dt>
              <dd>{meeting.previousMeetingNumber}</dd>
            </>
          )}
        </dl>
      </div>

      <div className="detail-card">
        <h2>Присъствали на срещата от страна на органите по чл. 5 от ЗППИ</h2>
        {meeting.officialAttendees?.length ? (
          <ul className="attendee-list">
            {meeting.officialAttendees.map((o, i) => (
              <li key={i}>
                <span className="name">{o.fullName}</span>
                {o.position && <span className="sub">{o.position}</span>}
              </li>
            ))}
          </ul>
        ) : (
          <p className="muted">Няма въведени.</p>
        )}
      </div>

      <div className="detail-card">
        <h2>Представители на интереси и други присъствали</h2>
        {meeting.attendees?.length ? (
          <ul className="attendee-list">
            {meeting.attendees.map((a, i) => (
              <li key={i}>
                <span className="name">{a.fullName}</span>
                {a.email && <span className="sub">{a.email}</span>}
                {a.legalEntityName && <span className="sub">{a.legalEntityName}</span>}
                {a.registrationNumber && <span className="sub">рег. № {a.registrationNumber}</span>}
              </li>
            ))}
          </ul>
        ) : (
          <p className="muted">Няма въведени.</p>
        )}
      </div>

      {hasAct && (
        <div className="detail-card">
          <h2>Проект на акт по чл. 3, ал. 1 ЗППИ</h2>
          <dl className="detail-list">
            {meeting.actType && (
              <>
                <dt>Вид</dt>
                <dd>{actTypeName(meeting.actType)}</dd>
              </>
            )}
            {actId && (
              <>
                <dt>Идентификатор</dt>
                <dd>{actId}</dd>
              </>
            )}
            {meeting.actLink && (
              <>
                <dt>Линк</dt>
                <dd>
                  <a href={meeting.actLink} target="_blank" rel="noreferrer">
                    {meeting.actLink}
                  </a>
                </dd>
              </>
            )}
            {meeting.actDescription && (
              <>
                <dt>Описание</dt>
                <dd>{meeting.actDescription}</dd>
              </>
            )}
          </dl>
        </div>
      )}

      <p className="row-actions">
        <Link to="/account/meetings">Обратно към списъка</Link>
        {canRecord && <Link to={`/account/meetings/${meeting.id}/edit`}>Редактирай</Link>}
      </p>
    </section>
  );
}
