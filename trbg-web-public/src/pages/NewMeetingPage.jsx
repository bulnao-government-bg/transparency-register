import { useEffect, useMemo, useRef, useState } from "react";
import FormError from "../components/FormError";
import { useNavigate, useParams } from "react-router-dom";
import { meetings } from "../api/meetings";
import { draftActs } from "../api/draftActs";
import { registryLookups } from "../api/registryLookups";
import { useAuth } from "../auth/AuthContext";
import AccordionSection from "../components/AccordionSection";
import DateInput from "../components/DateInput";
import DraftActRow from "../components/DraftActRow";
import DeadlineChip from "../components/DeadlineChip";
import { formatDate, todayIso } from "../utils/dateFormat";
import { daysUntil, meetingCorrectionDeadline } from "../utils/deadline";
import { ACT_TYPE_CONSULTATION, ACT_TYPE_PARLIAMENT_SIGNATURE } from "../utils/actIdentifierMask";
import { useAuthorityBodyName } from "../hooks/useAuthorityBodyName";
import { usePageHeader } from "../components/PageHeaderContext";

const EMPTY_OFFICIAL = { fullName: "", position: "" };
const EMPTY_ATTENDEE = { fullName: "", email: "", legalEntityName: "", registrationNumber: "" };
const EMPTY_DRAFT_ACT = { actType: "", actId: "", actLink: "", actDescription: "" };

/** Редовете на заредена среща за полетата: липсваща стойност (напр. от партньорското API) става "". */
function toRows(rows, empty) {
  if (!rows?.length) return [{ ...empty }];
  return rows.map((r) => Object.fromEntries(Object.keys(empty).map((key) => [key, r[key] ?? ""])));
}

const SECTIONS = [
  { id: "sec-basic", label: "Основни данни" },
  { id: "sec-officials", label: "Присъствали на срещата от страна на органите по чл. 5 от ЗППИ" },
  { id: "sec-attendees", label: "Представители на интереси и други присъствали" },
  { id: "sec-impact", label: "Желано въздействие" },
  { id: "sec-act", label: "Проекти на актове по чл. 3, ал. 1 ЗППИ" },
];

/** Picker за свързване с вече въведена предходна среща по същия въпрос — само в рамките на собствената институция. */
function PreviousMeetingPicker({ ownMeetings, loading, error, excludeId, selectedNumber, onSelect, onClear }) {
  const [query, setQuery] = useState("");

  const matches = useMemo(() => {
    const q = query.trim().toLowerCase();
    if (!q) return [];
    return ownMeetings
      .filter((m) => m.id !== excludeId)
      .filter((m) => [m.meetingNumber, m.topic].filter(Boolean).some((f) => f.toLowerCase().includes(q)))
      .slice(0, 20);
  }, [ownMeetings, query, excludeId]);

  if (selectedNumber) {
    const selected = ownMeetings.find((m) => m.meetingNumber === selectedNumber);
    return (
      <div className="notice">
        <strong>{selectedNumber}</strong>
        {selected && ` — ${formatDate(selected.meetingDate)} — ${selected.topic}`}
        <div>
          <button type="button" onClick={onClear}>
            Премахни избора
          </button>
        </div>
      </div>
    );
  }

  return (
    <>
      {loading && <p>Зареждане на срещите…</p>}
      {error && (
        <FormError>
          {error}
        </FormError>
      )}
      <input
        placeholder="Търси по номер или тема на среща..."
        aria-label="Търсене на предходна среща по номер или тема"
        value={query}
        onChange={(e) => setQuery(e.target.value)}
      />
      {matches.length > 0 && (
        <ul className="draft-act-matches">
          {matches.map((m) => (
            <li key={m.id}>
              <button type="button" onClick={() => onSelect(m.meetingNumber)}>
                <strong>{m.meetingNumber}</strong> — {formatDate(m.meetingDate)} — {m.topic}
              </button>
            </li>
          ))}
        </ul>
      )}
      {query.trim() && matches.length === 0 && !loading && <p>Няма съвпадения.</p>}
    </>
  );
}

export default function NewMeetingPage() {
  const { session } = useAuth();
  const navigate = useNavigate();
  const authorityBodyName = useAuthorityBodyName();
  const { id: editId } = useParams();
  const isEdit = Boolean(editId);

  const [authorityBodyCode, setAuthorityBodyCode] = useState(session.authorityBodyCode || "");
  const [meetingDate, setMeetingDate] = useState("");
  // Разделени полета (чл. 10, ал. 1, т. 4 от Наредбата третира темата и желаното въздействие
  // като отделни елементи) — backend-ът вече пази topic/desiredImpact като независими полета,
  // само UI-то преди сливаше визуално двете в едно textarea (UX преглед, т. 7).
  const [topic, setTopic] = useState("");
  const [desiredImpact, setDesiredImpact] = useState("");
  const [draftAct, setDraftAct] = useState({ ...EMPTY_DRAFT_ACT });
  const [previousMeetingNumber, setPreviousMeetingNumber] = useState("");
  const [officialAttendees, setOfficialAttendees] = useState([{ ...EMPTY_OFFICIAL }]);
  const [attendees, setAttendees] = useState([{ ...EMPTY_ATTENDEE }]);
  const [error, setError] = useState(null);
  const [submitting, setSubmitting] = useState(false);
  const [loading, setLoading] = useState(isEdit);
  const [result, setResult] = useState(null);
  const [meetingNumber, setMeetingNumber] = useState(null);
  const [correctionDeadline, setCorrectionDeadline] = useState(null);
  const [openSection, setOpenSection] = useState("sec-basic");
  const [errorSections, setErrorSections] = useState(new Set());

  const [ownMeetings, setOwnMeetings] = useState([]);
  const [ownMeetingsLoading, setOwnMeetingsLoading] = useState(false);
  const [ownMeetingsError, setOwnMeetingsError] = useState(null);

  const [dirty, setDirty] = useState(false);
  const isFirstRender = useRef(true);
  /** Проектът на акт, както е записан в коригираната среща. */
  const loadedActRef = useRef(null);

  /** Прост "мръсен" флаг — веднъж докоснато поле, до успешно завършено подаване (к3). */
  useEffect(() => {
    if (isFirstRender.current) {
      isFirstRender.current = false;
      return;
    }
    setDirty(true);
  }, [meetingDate, topic, desiredImpact, draftAct, previousMeetingNumber, officialAttendees, attendees]);

  /** Предупреждение при напускане на страницата с незапазени промени (к3). */
  useEffect(() => {
    function handleBeforeUnload(e) {
      if (!dirty) {
        return;
      }
      e.preventDefault();
      e.returnValue = "";
    }
    window.addEventListener("beforeunload", handleBeforeUnload);
    return () => window.removeEventListener("beforeunload", handleBeforeUnload);
  }, [dirty]);

  useEffect(() => {
    if (!isEdit) return;
    meetings
      .findById(editId)
      .then((m) => {
        // Данните, заредени за корекция, не бива да отбелязват формуляра като "мръсен" —
        // изкуствено връщаме флага, за да пропуснем следващото (единствено) минаване на
        // dirty-ефекта, предизвикано от тези setState-извиквания.
        isFirstRender.current = true;
        setAuthorityBodyCode(m.authorityBodyCode);
        setMeetingDate(m.meetingDate);
        setTopic(m.topic || "");
        setDesiredImpact(m.desiredImpact || "");
        setPreviousMeetingNumber(m.previousMeetingNumber || "");
        const act = {
          actType:
            m.actType ||
            (m.nationalAssemblySignature ? ACT_TYPE_PARLIAMENT_SIGNATURE : m.pokConsultationNumber ? ACT_TYPE_CONSULTATION : ""),
          actId: m.nationalAssemblySignature || m.pokConsultationNumber || "",
          actLink: m.actLink || "",
          actDescription: m.actDescription || "",
        };
        loadedActRef.current = {
          ...act,
          nationalAssemblySignature: m.nationalAssemblySignature || null,
          pokConsultationNumber: m.pokConsultationNumber || null,
          recordedType: m.actType || null,
        };
        setDraftAct(act);
        setOfficialAttendees(toRows(m.officialAttendees, EMPTY_OFFICIAL));
        setAttendees(toRows(m.attendees, EMPTY_ATTENDEE));
        setMeetingNumber(m.meetingNumber);
        setCorrectionDeadline(meetingCorrectionDeadline(m.registeredAt));
      })
      .catch((err) => setError(err.message))
      .finally(() => setLoading(false));
  }, [isEdit, editId]);

  useEffect(() => {
    if (!authorityBodyCode) return;
    setOwnMeetingsLoading(true);
    meetings
      .list(authorityBodyCode)
      .then(setOwnMeetings)
      .catch((err) => setOwnMeetingsError(err.message))
      .finally(() => setOwnMeetingsLoading(false));
  }, [authorityBodyCode]);

  function updateOfficial(index, field, value) {
    setOfficialAttendees((prev) => prev.map((o, i) => (i === index ? { ...o, [field]: value } : o)));
  }
  function updateAttendee(index, field, value) {
    setAttendees((prev) => prev.map((a, i) => (i === index ? { ...a, [field]: value } : a)));
  }
  function updateDraftAct(field, value) {
    setDraftAct((prev) => ({ ...prev, [field]: value }));
  }

  /** Живо търсене в parliament.bg/strategy.bg по въведения идентификатор — същото lookup поведение
   * като DraftActRow в SelfRegistrationPage/AddDraftActsPage. НЕ търси/свързва с вече декларираните
   * проекти на актове на представители на интереси — независим, свободен запис на тази страница. */
  async function runActLookup() {
    if (!draftAct.actId) return;
    const fetchResult =
      draftAct.actType === ACT_TYPE_CONSULTATION
        ? () => registryLookups.publicConsultation(draftAct.actId)
        : draftAct.actType === ACT_TYPE_PARLIAMENT_SIGNATURE
          ? () => registryLookups.parliamentBill(draftAct.actId)
          : null;
    if (!fetchResult) return;
    updateDraftAct("lookupState", "loading");
    // Само за същия вид и номер — отговор, изпреварен от редакция, не се прилага.
    const apply = (patch) =>
      setDraftAct((prev) =>
        prev.actType === draftAct.actType && prev.actId === draftAct.actId ? { ...prev, ...patch } : prev
      );
    try {
      const result = await fetchResult();
      if (result && result.found) {
        apply({ actLink: result.link, actDescription: result.title, lookupState: "found" });
      } else {
        apply({ lookupState: "not-found" });
      }
    } catch {
      apply({ lookupState: "error" });
    }
  }

  function toggleSection(id) {
    setOpenSection((prev) => (prev === id ? null : id));
  }

  function isSectionDone(id) {
    switch (id) {
      case "sec-basic":
        return Boolean(authorityBodyCode && meetingDate);
      case "sec-officials":
        return officialAttendees.some((o) => o.fullName.trim());
      case "sec-attendees":
        return attendees.some((a) => a.fullName.trim());
      case "sec-act":
        return Boolean(draftAct.actType || draftAct.actDescription.trim());
      case "sec-impact":
        return Boolean(topic.trim() && desiredImpact.trim());
      default:
        return false;
    }
  }

  function summaryFor(id) {
    switch (id) {
      case "sec-basic":
        return meetingDate ? formatDate(meetingDate) : "";
      case "sec-officials":
        return `${officialAttendees.filter((o) => o.fullName.trim()).length} добавени`;
      case "sec-attendees":
        return `${attendees.filter((a) => a.fullName.trim()).length} добавени`;
      case "sec-act":
        return draftAct.actType ? draftAct.actType : "Няма добавен";
      case "sec-impact":
        return topic ? `${topic.slice(0, 40)}...` : "Няма въведено";
      default:
        return "";
    }
  }

  function addOfficial() {
    setOfficialAttendees((prev) => [...prev, { ...EMPTY_OFFICIAL }]);
  }
  function removeOfficial(index) {
    setOfficialAttendees((prev) => prev.filter((_, i) => i !== index));
  }
  function addAttendee() {
    setAttendees((prev) => [...prev, { ...EMPTY_ATTENDEE }]);
  }
  function removeAttendee(index) {
    setAttendees((prev) => prev.filter((_, i) => i !== index));
  }

  /** Проектите на актове (сек. 5) остават по избор — всичко останало е задължително по
   * Наредбата (чл. 10, ал. 1): датата, поне един представител на органа с имена+длъжност,
   * поне един представител на интереси с имена+е-поща, темата и желаното въздействие.
   * Проверката е в JS, не само HTML5 required — секциите на accordion-а рендерат тялото си
   * само докато са отворени ({@code open && <div className="reg-acc-body">}), затова
   * required атрибут в затворена секция изобщо не участва в native submit валидацията. */
  function validate() {
    const errors = new Set();
    if (!meetingDate) errors.add("sec-basic");
    if (!officialAttendees.some((o) => o.fullName.trim() && o.position.trim())) errors.add("sec-officials");
    // Всеки попълнен ред иска имена и е-поща; изцяло празните редове се пропускат.
    const filledAttendees = attendees.filter((a) => Object.values(a).some((v) => v?.trim()));
    if (!filledAttendees.length || filledAttendees.some((a) => !a.fullName?.trim() || !a.email?.trim())) {
      errors.add("sec-attendees");
    }
    if (!topic.trim() || !desiredImpact.trim()) errors.add("sec-impact");
    return errors;
  }

  /** Скролва до раздела с id sectionId и премества фокуса върху него (к2) — секцията приема
   * програмен фокус чрез tabIndex={-1} (виж AccordionSection.jsx). */
  function focusSection(sectionId) {
    requestAnimationFrame(() => {
      const el = document.getElementById(sectionId);
      el?.scrollIntoView({ behavior: "smooth", block: "start" });
      el?.focus();
    });
  }

  async function handleSubmit(e) {
    e.preventDefault();
    const errors = validate();
    if (errors.size > 0) {
      setErrorSections(errors);
      const firstErrorSection = SECTIONS.find((s) => errors.has(s.id))?.id || openSection;
      setOpenSection(firstErrorSection);
      focusSection(firstErrorSection);
      setError("Моля, попълнете задължителните полета, отбелязани по-долу.");
      return;
    }
    setErrorSections(new Set());
    setSubmitting(true);
    setError(null);
    const isParliamentSignature = draftAct.actType === ACT_TYPE_PARLIAMENT_SIGNATURE;
    const isConsultation = draftAct.actType === ACT_TYPE_CONSULTATION;
    const loaded = loadedActRef.current;
    // Непипнат вид и номер: връщат се записаните номера, каквито и да са.
    const sameNumber = loaded && loaded.actType === draftAct.actType && loaded.actId === draftAct.actId;
    const payload = {
      meetingDate,
      topic,
      desiredImpact,
      nationalAssemblySignature: sameNumber
        ? loaded.nationalAssemblySignature
        : isParliamentSignature ? draftAct.actId || null : null,
      pokConsultationNumber: sameNumber ? loaded.pokConsultationNumber : isConsultation ? draftAct.actId || null : null,
      actType: draftAct.actType || null,
      actLink: draftAct.actLink || null,
      actDescription: draftAct.actDescription || null,
      previousMeetingNumber: previousMeetingNumber || null,
      officialAttendees: officialAttendees.filter((o) => o.fullName.trim()),
      attendees: attendees
        .filter((a) => a.fullName.trim())
        .map((a) => ({
          fullName: a.fullName,
          email: a.email,
          legalEntityName: a.legalEntityName || null,
          registrationNumber: a.registrationNumber || null,
        })),
    };
    try {
      // Процес: (1) намери/регистрирай проекта на акт в М05 — ПРЕДИ да впишеш срещата, (2)
      // впиши/коригирай самата среща, (3) чак тогава свържи. Виж коментара на ensureDraftActId.
      const actId = await ensureDraftActId(payload);
      if (isEdit) {
        await meetings.amend(editId, payload);
        if (loaded && !(sameNumber && loaded.actLink === draftAct.actLink)) await unlinkPreviousAct(loaded, actId);
        if (actId) await linkDraftAct(actId, meetingNumber);
        setDirty(false);
        navigate("/account/meetings");
      } else {
        const response = await meetings.submit(payload);
        if (actId) await linkDraftAct(actId, response.meetingNumber);
        setResult(response);
        setDirty(false);
      }
    } catch (err) {
      setError(err.message);
    } finally {
      setSubmitting(false);
    }
  }

  /**
   * "Проект на акт по чл. 3, ал. 1 ЗППИ" (тук, свободен текст при вписване) и "Обвързани
   * проекти на актове по чл. 11 от Наредбата" (М05 регистър) са едно и също нещо откъм
   * потребителя — вместо да иска отделно ръчно свързване след вписването, самото вписване
   * автоматично намира (по act_type+identifier+publicationUrl, съставния уникален ключ на М05)
   * или регистрира съответния запис в М05, ПРЕДИ да се впише самата среща (найденият/регистриран
   * акт вече съществува в draft_act, готов да бъде свързан веднага след вписването). Best-effort
   * — грешка тук НЕ проваля вписването на срещата (връща null, вписването продължава без
   * автоматично свързване; ръчното "Свържи с проект на акт" остава fallback).
   */
  async function ensureDraftActId(payload) {
    if (!payload.actType || !payload.actLink) return null;
    const identifier = payload.nationalAssemblySignature || payload.pokConsultationNumber || null;
    try {
      const all = await draftActs.listAll();
      const existing = all.find(
        (a) => a.actType === payload.actType && (a.identifier || null) === identifier && a.publicationUrl === payload.actLink
      );
      if (existing) return existing.id;
      const created = await draftActs.register({
        actType: payload.actType,
        identifier,
        title: payload.actDescription || null,
        publicationUrl: payload.actLink,
      });
      return created.id;
    } catch {
      return null;
    }
  }

  /** Сменен проект на акт: разкача само връзката към предишния — другите ръчно добавени остават.
   * Best-effort като свързването; ръчното „Разкачи“ остава достъпно. */
  async function unlinkPreviousAct(previous, newActId) {
    if (!previous.recordedType || !previous.actLink) return;
    const identifier = previous.nationalAssemblySignature || previous.pokConsultationNumber || null;
    try {
      const linked = await draftActs.listForMeeting(meetingNumber);
      const old = linked.find(
        (a) =>
          a.actType === previous.recordedType &&
          (a.identifier || null) === identifier &&
          a.publicationUrl === previous.actLink
      );
      if (old && old.id !== newActId) await draftActs.unlinkMeeting(old.id, meetingNumber);
    } catch {
      // виж коментара по-горе
    }
  }

  async function linkDraftAct(actId, targetMeetingNumber) {
    try {
      await draftActs.linkMeeting(actId, targetMeetingNumber);
    } catch {
      // best-effort — виж коментара на ensureDraftActId; ръчното свързване остава достъпно.
    }
  }

  usePageHeader(
    result ? "Срещата е вписана" : isEdit ? `Корекция на среща ${meetingNumber || ""}` : "Вписване на среща"
  );

  // Изтекъл 3-дневен прозорец (чл. 10, ал. 3) — корекция вече не е възможна: блокираме
  // подаването, вместо да оставим бекендът да го отхвърли след „Изпращане…".
  const correctionClosed = isEdit && correctionDeadline && daysUntil(correctionDeadline) < 0;

  if (loading) {
    return (
      <section className="narrow">
        <p>Зареждане…</p>
      </section>
    );
  }

  if (result) {
    return (
      <section className="narrow">
        <p>
          Регистрационен номер: <strong>{result.meetingNumber}</strong>
        </p>
        <p className="notice notice-info">
          Корекции са възможни до края на третия ден от вписването (ако е събота или неделя — до края на понеделника), чл. 10, ал. 3 от Наредбата. Оттегляне не е възможно.
        </p>
        <button type="button" onClick={() => navigate("/account/meetings")}>
          Обратно към списъка
        </button>
      </section>
    );
  }

  return (
    <section className="medium">
      {isEdit && correctionClosed && (
        <FormError>
          Изтекъл е 3-дневният срок за корекция по чл. 10, ал. 3 от Наредбата — промени по тази
          среща вече не са възможни.
        </FormError>
      )}
      {isEdit && !correctionClosed && (
        <p className="notice notice-info">
          Корекции са възможни само до края на третия ден от вписването — ако е събота или неделя, до края на понеделника (чл. 10, ал. 3 от Наредбата).
          {correctionDeadline && (
            <>
              {" "}
              <DeadlineChip deadline={correctionDeadline} />
            </>
          )}
        </p>
      )}
      {!authorityBodyCode && (
        <FormError>
          Текущият потребител няма зададена институция по чл. 5 — свържете се с администратор на институцията или се
          регистрирайте отново с попълнен код на институцията.
        </FormError>
      )}
      <form className="stacked-form reg-accordion" onSubmit={handleSubmit}>
        <AccordionSection
          sections={SECTIONS}
          openSection={openSection}
          onToggle={toggleSection}
          isSectionDone={isSectionDone}
          summaryFor={summaryFor}
          errorSections={errorSections}
          id="sec-basic"
          label="Основни данни"
        >
          <label>
            Орган по чл. 5
            <input value={authorityBodyName(authorityBodyCode)} disabled />
          </label>
          <label>
            Дата на срещата
            <DateInput value={meetingDate} onChange={setMeetingDate} maxIso={todayIso()} required />
          </label>
          <fieldset>
            <legend>Номер на предходна среща по същия въпрос</legend>
            <PreviousMeetingPicker
              ownMeetings={ownMeetings}
              loading={ownMeetingsLoading}
              error={ownMeetingsError}
              excludeId={editId}
              selectedNumber={previousMeetingNumber}
              onSelect={setPreviousMeetingNumber}
              onClear={() => setPreviousMeetingNumber("")}
            />
          </fieldset>
        </AccordionSection>

        <AccordionSection
          sections={SECTIONS}
          openSection={openSection}
          onToggle={toggleSection}
          isSectionDone={isSectionDone}
          summaryFor={summaryFor}
          errorSections={errorSections}
          id="sec-officials"
          label="Присъствали на срещата от страна на органите по чл. 5 от ЗППИ"
        >
          <fieldset>
            <legend>Присъствали на срещата от страна на органите по чл. 5 от ЗППИ</legend>
            {officialAttendees.map((o, i) => (
              <div className="repeatable-row" key={i}>
                <input
                  placeholder="Имена на присъствалия"
                  aria-label="Имена на присъствалия"
                  value={o.fullName}
                  onChange={(e) => updateOfficial(i, "fullName", e.target.value)}
                />
                <input
                  placeholder="Длъжност"
                  aria-label="Длъжност на присъствал"
                  value={o.position}
                  onChange={(e) => updateOfficial(i, "position", e.target.value)}
                />
                {officialAttendees.length > 1 && (
                  <button type="button" className="remove-row" onClick={() => removeOfficial(i)}>
                    Премахни
                  </button>
                )}
              </div>
            ))}
            <button type="button" className="add-row-button" onClick={addOfficial}>
              + Добави
            </button>
          </fieldset>
        </AccordionSection>

        <AccordionSection
          sections={SECTIONS}
          openSection={openSection}
          onToggle={toggleSection}
          isSectionDone={isSectionDone}
          summaryFor={summaryFor}
          errorSections={errorSections}
          id="sec-attendees"
          label="Представители на интереси и други присъствали"
        >
          <fieldset>
            <legend>Представители на интереси и други присъствали</legend>
            {attendees.map((a, i) => (
              <div className="repeatable-row attendee-row" key={i}>
                <input
                  placeholder="Имена на присъствалия"
                  aria-label="Имена на присъствалия"
                  value={a.fullName}
                  onChange={(e) => updateAttendee(i, "fullName", e.target.value)}
                />
                <input
                  type="email"
                  inputMode="email"
                  placeholder="Е-поща"
                  aria-label="Е-поща на представител"
                  value={a.email}
                  onChange={(e) => updateAttendee(i, "email", e.target.value)}
                />
                <input
                  placeholder="Наименование на ЮЛ (ако е приложимо)"
                  aria-label="Наименование на ЮЛ (ако е приложимо)"
                  value={a.legalEntityName}
                  onChange={(e) => updateAttendee(i, "legalEntityName", e.target.value)}
                />
                <input
                  placeholder="Номер от регистъра (ако е приложимо)"
                  aria-label="Номер от регистъра (ако е приложимо)"
                  value={a.registrationNumber}
                  onChange={(e) => updateAttendee(i, "registrationNumber", e.target.value)}
                />
                {attendees.length > 1 && (
                  <button type="button" className="remove-row" onClick={() => removeAttendee(i)}>
                    Премахни
                  </button>
                )}
              </div>
            ))}
            <button type="button" className="add-row-button" onClick={addAttendee}>
              + Добави участник
            </button>
          </fieldset>
        </AccordionSection>

        <AccordionSection
          sections={SECTIONS}
          openSection={openSection}
          onToggle={toggleSection}
          isSectionDone={isSectionDone}
          summaryFor={summaryFor}
          errorSections={errorSections}
          id="sec-impact"
          label="Желано въздействие"
        >
          <label>
            Тема на срещата
            <input value={topic} onChange={(e) => setTopic(e.target.value)} required />
          </label>
          <label>
            Желано въздействие на представителя на интереси върху съдържанието на акта
            <textarea
              className="draft-act-description"
              value={desiredImpact}
              onChange={(e) => setDesiredImpact(e.target.value)}
              required
            />
          </label>
        </AccordionSection>

        <AccordionSection
          sections={SECTIONS}
          openSection={openSection}
          onToggle={toggleSection}
          isSectionDone={isSectionDone}
          summaryFor={summaryFor}
          errorSections={errorSections}
          id="sec-act"
          label="Проекти на актове по чл. 3, ал. 1 ЗППИ"
        >
          <fieldset>
            <legend>Проекти на актове по чл. 3, ал. 1 ЗППИ, по които се осъществява представителство</legend>
            <DraftActRow
              d={draftAct}
              onUpdate={updateDraftAct}
              onRemove={() => setDraftAct({ ...EMPTY_DRAFT_ACT })}
              canRemove={Boolean(draftAct.actType || draftAct.actId || draftAct.actDescription)}
              onIdBlur={runActLookup}
              lockDescriptionOnAutoFill
              optional
              noLinkHint="Без линк срещата се записва без връзка с проект на акт от списъка."
            />
          </fieldset>
        </AccordionSection>

        {error && (
          <FormError>
            {error}
          </FormError>
        )}
        <button type="submit" disabled={submitting || !authorityBodyCode || correctionClosed}>
          {submitting ? "Изпращане…" : isEdit ? "Запази корекцията" : "Впиши срещата"}
        </button>
      </form>
    </section>
  );
}
