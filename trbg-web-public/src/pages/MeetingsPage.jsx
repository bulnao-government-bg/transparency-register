import { useEffect, useMemo, useState } from "react";
import FormError from "../components/FormError";
import { Link, useSearchParams } from "react-router-dom";
import { meetings } from "../api/meetings";
import { draftActs } from "../api/draftActs";
import { useAuth } from "../auth/AuthContext";
import { formatDate } from "../utils/dateFormat";
import { daysUntil, meetingCorrectionDeadline } from "../utils/deadline";
import { useAuthorityBodyName } from "../hooks/useAuthorityBodyName";
import { useActTypeName } from "../hooks/useActTypeName";
import { usePageHeader } from "../components/PageHeaderContext";
import Modal from "../components/Modal";
import Icon from "../components/Icon";
import LinkPickerModal from "../components/LinkPickerModal";
import Toast from "../components/Toast";

/** Полетата, в които "Търсене" гледа — номер, дата, тема, имена/имейл/ЮЛ/рег. номер на присъствалите. */
function matchesQuery(m, query) {
  const q = query.trim().toLowerCase();
  if (!q) return true;
  const haystacks = [
    m.meetingNumber,
    formatDate(m.meetingDate),
    m.topic,
    ...(m.officialAttendees || []).map((o) => o.fullName),
    ...(m.attendees || []).flatMap((a) => [a.fullName, a.email, a.legalEntityName, a.registrationNumber]),
  ];
  return haystacks.filter(Boolean).some((f) => f.toLowerCase().includes(q));
}

function actLabel(a) {
  return a.title || a.identifier || a.id;
}

function attendeeNames(m) {
  return (m.attendees || []).map((a) => a.fullName).filter(Boolean).join(", ") || "—";
}

function attendeeRegistrationNumbers(m) {
  const numbers = (m.attendees || []).map((a) => a.registrationNumber).filter(Boolean);
  return [...new Set(numbers)].join(", ") || "—";
}

export default function MeetingsPage() {
  const { session } = useAuth();
  const authorityBodyName = useAuthorityBodyName();
  const actTypeName = useActTypeName();
  // Двете институционални роли ползват СЪЩИЯ компонент, скоупнат към
  // institution.authorityBodyCode на бекенда, и могат да протоколират/редактират
  // срещи наравно (CALENDAR_USER, INSTITUTION_ADMIN — виж
  // SecurityConfig.MEETING_WRITE_ROLES); представителят на интереси вижда само срещите,
  // в които участва, без право да пише.
  const canRecord =
    session.role === "CALENDAR_USER" ||
    session.role === "INSTITUTION_ADMIN";
  const isInstitutionSide = canRecord;
  const canLinkActs = canRecord;
  const [list, setList] = useState([]);
  const [acts, setActs] = useState([]);
  // Търсенето и филтърът по връзка живеят в URL (не useState) — резултат от търсене
  // трябва да може да се bookmark-не/сподели и да оцелее презареждане (чл. извън
  // Наредбата, чиста UX необходимост за екран със списък).
  const [searchParams, setSearchParams] = useSearchParams();
  const query = searchParams.get("q") || "";
  const linkFilter = searchParams.get("filter") || "all"; // all | linked | unlinked | chain
  function setQuery(next) {
    setSearchParams(
      (prev) => {
        const p = new URLSearchParams(prev);
        if (next) p.set("q", next);
        else p.delete("q");
        return p;
      },
      { replace: true }
    );
  }
  function setLinkFilter(next) {
    setSearchParams(
      (prev) => {
        const p = new URLSearchParams(prev);
        if (next && next !== "all") p.set("filter", next);
        else p.delete("filter");
        return p;
      },
      { replace: true }
    );
  }
  const [error, setError] = useState(null);
  const [loading, setLoading] = useState(true);

  const [drawerMeetingId, setDrawerMeetingId] = useState(null);
  const [pickerOpen, setPickerOpen] = useState(false);
  const [linkBusy, setLinkBusy] = useState(false);
  const [linkError, setLinkError] = useState(null);
  const [toast, setToast] = useState(null);

  function refresh() {
    setLoading(true);
    meetings
      .list(session.authorityBodyCode)
      .then(setList)
      .catch((err) => setError(err.message))
      .finally(() => setLoading(false));
  }

  useEffect(refresh, [session.authorityBodyCode]);

  // listAll (глобален обхват, не институционалния list()) — свързването на среща с проект може
  // да реферира акт, регистриран от друга институция (виж DraftActController коментара).
  function refreshActs() {
    return draftActs
      .listAll()
      .then(setActs)
      .catch(() => setActs([]));
  }

  useEffect(() => {
    // /api/v1/draft-acts е само за институционалните роли — представителят на интереси
    // не бива дори да го вика (по-рано 403 + агресивният ре-логин в client.js го
    // изхвърляше от „Срещи").
    if (canLinkActs) refreshActs();
  }, [canLinkActs]);

  // "Обвързан акт" колона — един fetch на всички проекти на актове, не по N заявки на среща.
  const linkedActByMeeting = useMemo(() => {
    const byMeeting = {};
    for (const act of acts) {
      for (const meetingNumber of act.linkedMeetingNumbers) {
        byMeeting[meetingNumber] = act;
      }
    }
    return byMeeting;
  }, [acts]);

  // "Част от верига" — среща с предходна среща по същия въпрос, или референтна като
  // предходна на друга среща (двупосочна проверка, matching прототипа).
  const chainMeetingNumbers = useMemo(() => {
    const set = new Set();
    for (const m of list) {
      if (m.previousMeetingNumber) {
        set.add(m.meetingNumber);
        set.add(m.previousMeetingNumber);
      }
    }
    return set;
  }, [list]);

  const filtered = useMemo(() => {
    const byQuery = list.filter((m) => matchesQuery(m, query));
    const byLink = byQuery.filter((m) => {
      if (linkFilter === "linked") return Boolean(linkedActByMeeting[m.meetingNumber]);
      if (linkFilter === "unlinked") return !linkedActByMeeting[m.meetingNumber];
      if (linkFilter === "chain") return chainMeetingNumbers.has(m.meetingNumber);
      return true;
    });
    // без клиентско пресортиране — бекендът вече връща по дата на въвеждане, най-новите първи
    // (виж MeetingController#list).
    return byLink;
  }, [list, query, linkFilter, linkedActByMeeting, chainMeetingNumbers]);

  const subtitle =
    session.role === "INSTITUTION_ADMIN"
      ? `Всички срещи на институцията (${authorityBodyName(session.authorityBodyCode)}) — можете да протоколирате нови срещи и да редактирате съществуващи (чл. 9, ал. 4 от Наредбата).`
      : canRecord
        ? `Срещи, протоколирани от Ваша страна като оправомощено лице на орган по чл. 5 (${authorityBodyName(session.authorityBodyCode)}).`
        : "Срещи, в които сте вписан(и) като участник. Протоколирането на срещата е задължение на органа по чл. 5 от ЗППИ, не на представителя на интереси.";
  usePageHeader("Срещи", subtitle);

  const drawerMeeting = drawerMeetingId ? list.find((m) => m.id === drawerMeetingId) : null;
  const drawerLinkedActs = drawerMeeting
    ? acts.filter((a) => a.linkedMeetingNumbers.includes(drawerMeeting.meetingNumber))
    : [];

  function openMeeting(id) {
    setDrawerMeetingId(id);
    setLinkError(null);
  }
  function closeDrawer() {
    setDrawerMeetingId(null);
    setLinkError(null);
  }

  function openPrevious(meetingNumber) {
    const prev = list.find((m) => m.meetingNumber === meetingNumber);
    if (prev) openMeeting(prev.id);
  }

  async function unlinkAct(actId) {
    if (!drawerMeeting) return;
    if (!window.confirm("Да разкача ли срещата от този проект на акт? Действието се записва в одитния журнал.")) {
      return;
    }
    setLinkBusy(true);
    setLinkError(null);
    try {
      await draftActs.unlinkMeeting(actId, drawerMeeting.meetingNumber);
      await refreshActs();
      setToast({ ok: false, message: "Връзката беше премахната." });
    } catch (err) {
      setLinkError(err.message);
    } finally {
      setLinkBusy(false);
    }
  }

  const pickerCandidates = drawerMeeting
    ? acts
        .filter((a) => !a.linkedMeetingNumbers.includes(drawerMeeting.meetingNumber))
        .map((a) => ({
          id: a.id,
          title: actLabel(a),
          subtitle: `${actTypeName(a.actType)}${a.identifier ? " · " + a.identifier : ""}`,
          searchText: [a.title, a.identifier, actTypeName(a.actType)].filter(Boolean).join(" "),
        }))
    : [];

  async function confirmLinkActs(selectedActIds) {
    if (!drawerMeeting) return;
    setLinkBusy(true);
    setLinkError(null);
    try {
      await Promise.all(selectedActIds.map((actId) => draftActs.linkMeeting(actId, drawerMeeting.meetingNumber)));
      await refreshActs();
      setPickerOpen(false);
      const repCount = (drawerMeeting.attendees || []).length;
      setToast({ ok: true, message: `Свързано успешно. Изпратено уведомление до ${repCount} представители на интереси.` });
    } catch (err) {
      setLinkError(err.message);
    } finally {
      setLinkBusy(false);
    }
  }

  return (
    <section>
      <div className="toolbar">
        <div className="filters">
          <div className="search-form" style={{ margin: 0 }}>
            <div className="search-wrap">
              <span className="ic" aria-hidden="true">🔎</span>
              <input
                value={query}
                onChange={(e) => setQuery(e.target.value)}
                placeholder="Търси по номер, тема, име на присъствал…"
                aria-label="Търсене на срещи"
              />
            </div>
          </div>
          <select value={linkFilter} onChange={(e) => setLinkFilter(e.target.value)}>
            <option value="all">Всички срещи</option>
            {canLinkActs && <option value="linked">Свързани с проект</option>}
            {canLinkActs && <option value="unlinked">Не са свързани с проект</option>}
            <option value="chain">Част от верига</option>
          </select>
        </div>
        {canRecord && (
          <Link to="/account/meetings/new" className="button-link">
            + Впиши нова среща
          </Link>
        )}
      </div>

      {loading && <p>Зареждане…</p>}
      {error && (
        <FormError>
          {error}
        </FormError>
      )}

      <div className="card">
      <table className="results-table">
        <thead>
          <tr>
            <th className="col-tight">Номер</th>
            <th className="col-tight">Дата</th>
            <th>Представители на интереси</th>
            <th className="col-tight">Рег. номер</th>
            <th>Тема</th>
            {canLinkActs && <th>Обвързан акт</th>}
            {isInstitutionSide && <th className="col-tight">Действия</th>}
          </tr>
        </thead>
        <tbody>
          {filtered.length === 0 && !loading && (
            <tr>
              <td colSpan={5 + (canLinkActs ? 1 : 0) + (isInstitutionSide ? 1 : 0)}>Няма срещи.</td>
            </tr>
          )}
          {filtered.map((m) => {
            const linkedAct = linkedActByMeeting[m.meetingNumber];
            const correctionDeadline = meetingCorrectionDeadline(m.registeredAt);
            const canCorrect = correctionDeadline && daysUntil(correctionDeadline) >= 0;
            return (
            <tr
              key={m.meetingNumber}
              className="clickable-row"
              role="button"
              tabIndex={0}
              aria-label={`Отвори среща № ${m.meetingNumber} от ${formatDate(m.meetingDate)}`}
              onClick={() => openMeeting(m.id)}
              onKeyDown={(e) => {
                if (e.target !== e.currentTarget) return;
                if (e.key === "Enter" || e.key === " ") {
                  e.preventDefault();
                  openMeeting(m.id);
                }
              }}
            >
              <td className="col-tight">
                {m.meetingNumber}
                {m.previousMeetingNumber && (
                  <div className="muted" style={{ fontSize: "0.75rem" }}>
                    ↳ предх. {m.previousMeetingNumber}
                  </div>
                )}
              </td>
              <td className="col-tight">{formatDate(m.meetingDate)}</td>
              <td className="clamp-2">
                <div className="clamp-2-inner" title={attendeeNames(m)}>
                  {attendeeNames(m)}
                </div>
              </td>
              <td className="clamp-2 mono">
                <div className="clamp-2-inner" title={attendeeRegistrationNumbers(m)}>
                  {attendeeRegistrationNumbers(m)}
                </div>
              </td>
              <td className="clamp-2">
                <div className="clamp-2-inner" title={m.topic}>
                  {m.topic}
                </div>
              </td>
              {canLinkActs && (
                <td className="linked-act-cell">
                  {linkedAct ? (
                    <>
                      <span className="badge badge-success">Свързан</span>
                      <span className="linked-act-title" title={actLabel(linkedAct)}>
                        {actLabel(linkedAct)}
                      </span>
                    </>
                  ) : (
                    <span className="badge badge-error">Не е свързана</span>
                  )}
                </td>
              )}
              {isInstitutionSide && (
                <td className="row-actions" onClick={(e) => e.stopPropagation()}>
                  <Link
                    to={`/account/meetings/${m.id}`}
                    className="icon-button-link"
                    title="Прегледай"
                    aria-label="Прегледай"
                  >
                    <Icon name="eye" />
                  </Link>
                  {canRecord && canCorrect && (
                    <Link
                      to={`/account/meetings/${m.id}/edit`}
                      className="icon-button-link"
                      title="Редактирай"
                      aria-label="Редактирай"
                    >
                      <Icon name="edit" />
                    </Link>
                  )}
                </td>
              )}
            </tr>
            );
          })}
        </tbody>
      </table>
      </div>
      {canRecord && (
        <p className="lead">Корекция е възможна само в 3-дневен срок от подаването (чл. 10, ал. 3 от Наредбата).</p>
      )}

      <Modal
        open={Boolean(drawerMeeting)}
        onClose={closeDrawer}
        title={drawerMeeting ? `Среща № ${drawerMeeting.meetingNumber}` : ""}
        subtitle={drawerMeeting ? `Дата на срещата: ${formatDate(drawerMeeting.meetingDate)}` : ""}
        footer={
          <>
            <button type="button" className="link-button" onClick={closeDrawer}>
              Затвори
            </button>
            {canLinkActs && (
              <button type="button" onClick={() => setPickerOpen(true)}>
                🔗 Свържи с проект на акт
              </button>
            )}
          </>
        }
      >
        {drawerMeeting && (
          <>
            <div className="field-grid">
              <div className="field">
                <div className="k">Дата на срещата</div>
                <div className="v">{formatDate(drawerMeeting.meetingDate)}</div>
              </div>
              <div className="field">
                <div className="k">Предходен номер на среща</div>
                <div className="v">
                  {drawerMeeting.previousMeetingNumber ? (
                    <button
                      type="button"
                      className="link-button"
                      onClick={() => openPrevious(drawerMeeting.previousMeetingNumber)}
                    >
                      {drawerMeeting.previousMeetingNumber}
                    </button>
                  ) : (
                    "— (първа среща по темата)"
                  )}
                </div>
              </div>
              <div className="field full">
                <div className="k">Присъствали на срещата от страна на органите по чл. 5 от ЗППИ</div>
                <div className="v">
                  {(drawerMeeting.officialAttendees || [])
                    .map((o) => `${o.fullName}${o.position ? ` (${o.position})` : ""}`)
                    .join(", ") || "—"}
                </div>
              </div>
              <div className="field full">
                <div className="k">Представители на интереси</div>
                <div className="v">{(drawerMeeting.attendees || []).map((a) => a.fullName).join(", ") || "—"}</div>
              </div>
              <div className="field full">
                <div className="k">Тема на срещата</div>
                <div className="v">{drawerMeeting.topic}</div>
              </div>
              {drawerMeeting.desiredImpact && (
                <div className="field full">
                  <div className="k">Желано въздействие върху акта</div>
                  <div className="v">{drawerMeeting.desiredImpact}</div>
                </div>
              )}
              {(drawerMeeting.nationalAssemblySignature || drawerMeeting.pokConsultationNumber) && (
                <div className="field full">
                  <div className="k">Посочена сигнатура / № консултация при вписване</div>
                  <div className="v">{drawerMeeting.nationalAssemblySignature || drawerMeeting.pokConsultationNumber}</div>
                </div>
              )}
            </div>

            <div className="subhead">
              <h3>Обвързани проекти на актове</h3>
            </div>
            {linkError && (
              <FormError>
                {linkError}
              </FormError>
            )}
            {drawerLinkedActs.length === 0 ? (
              <div className="empty-note">
                Все още няма обвързан проект на акт. Използвайте бутона по-долу, когато темата бъде публикувана.
              </div>
            ) : (
              drawerLinkedActs.map((a) => {
                const linkedAt = (a.linkedMeetings || []).find(
                  (l) => l.meetingNumber === drawerMeeting.meetingNumber
                )?.linkedAt;
                return (
                <div className="link-card" key={a.id}>
                  <div>
                    <div className="t">
                      {actTypeName(a.actType)}
                      {a.identifier ? ` (${a.identifier})` : ""} — {actLabel(a)}
                    </div>
                    <div className="s">{a.publicationUrl}</div>
                    {linkedAt && <div className="s">Свързан на {formatDate(linkedAt)}</div>}
                  </div>
                  <div style={{ display: "flex", gap: "0.4rem" }}>
                    <Link
                      to={`/account/draft-acts/${a.id}`}
                      className="icon-button-link"
                      title="Отвори проекта"
                      aria-label="Отвори проекта"
                    >
                      <span aria-hidden="true">📄</span>
                    </Link>
                    {canLinkActs && (
                      <button type="button" className="remove-row" disabled={linkBusy} onClick={() => unlinkAct(a.id)}>
                        Разкачи
                      </button>
                    )}
                  </div>
                </div>
                );
              })
            )}

            <p className="notice notice-info" style={{ marginTop: "1rem" }}>
              Обвързването се извършва по чл. 11, ал. 1 от Наредбата — след публикуване на проекта, чието съдържание
              включва темата на тази среща. Действието се записва в одитния журнал и автоматично уведомява
              участвалите представители на интереси.
            </p>
          </>
        )}
      </Modal>

      {drawerMeeting && (
        <LinkPickerModal
          open={pickerOpen}
          onClose={() => setPickerOpen(false)}
          title={`Свържи среща № ${drawerMeeting.meetingNumber} с проект на акт`}
          searchPlaceholder="Търси по идентификатор или наименование..."
          candidates={pickerCandidates}
          busy={linkBusy}
          onConfirm={confirmLinkActs}
          hint={(n) =>
            n === 0
              ? "Изберете поне един запис."
              : `${n} избран(и) проект(и). При потвърждение ще бъдат уведомени представителите на интереси от тази среща.`
          }
        />
      )}

      <Toast toast={toast} onDismiss={() => setToast(null)} />
    </section>
  );
}
