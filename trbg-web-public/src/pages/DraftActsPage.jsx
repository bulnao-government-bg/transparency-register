import { useEffect, useMemo, useState } from "react";
import FormError from "../components/FormError";
import { draftActs } from "../api/draftActs";
import { meetings } from "../api/meetings";
import { registryLookups } from "../api/registryLookups";
import { useAuth } from "../auth/AuthContext";
import { formatDate, sortByDateDesc } from "../utils/dateFormat";
import { useActTypeName } from "../hooks/useActTypeName";
import { usePageHeader } from "../components/PageHeaderContext";
import Modal from "../components/Modal";
import Icon from "../components/Icon";
import LinkPickerModal from "../components/LinkPickerModal";
import Toast from "../components/Toast";
import DraftActRow from "../components/DraftActRow";
import { ACT_TYPE_CONSULTATION, ACT_TYPE_PARLIAMENT_SIGNATURE } from "../utils/actIdentifierMask";

const EMPTY_DRAFT_ACT = { actType: "", actId: "", actLink: "", actDescription: "" };

function actLabel(a) {
  return a.title || a.identifier || a.id;
}

function matchesActQuery(a, query) {
  const q = query.trim().toLowerCase();
  if (!q) return true;
  return [a.identifier, a.title].filter(Boolean).some((f) => f.toLowerCase().includes(q));
}

/**
 * Предложения за автоматично съпоставяне — срещи от собствената институция, чиято посочена
 * при вписване сигнатура/№ консултация (очакван акт, стъпка 5 от "Впиши среща") съвпада с вече
 * публикуван проект на акт, но връзката все още не е потвърдена (чл. 11, ал. 1 от Наредбата).
 * Сравнява само по стойност (не по вид) — М04's среща пази собствено, отделно поле
 * (nationalAssemblySignature/pokConsultationNumber), не М05's actType/identifier модел.
 */
function computeSuggestions(acts, ownMeetings) {
  const suggestions = [];
  for (const act of acts) {
    if (!act.identifier) continue;
    for (const m of ownMeetings) {
      if (act.linkedMeetingNumbers.includes(m.meetingNumber)) continue;
      const matches =
        act.identifier === m.nationalAssemblySignature || act.identifier === m.pokConsultationNumber;
      if (matches) suggestions.push({ act, meeting: m });
    }
  }
  return suggestions;
}

/**
 * Layout от prototip-obvarzvane-sreshti-aktove.html — предложения за авто-съвпадение + списък
 * от проекти на актове (срещите си имат собствен екран, "Календар за срещи" — виж
 * MeetingsPage.jsx, вече не таб тук). Клик на ред отваря плъзгащ се панел вдясно със
 * "законодателен отпечатък" (верига от свързани срещи) вместо навигация към отделна страница;
 * свързването минава през модал с чеклист+търсене (няколко срещи наведнъж, едно потвърждение).
 *
 * Picker-ът (за "Свържи среща") е независим от drawer-а (viz. {@code pickerActId} vs.
 * {@code drawerActId}) — достъпен и от бутона в drawer-а, и directно от иконка на всеки ред в
 * таблицата (пряк път, без да се отваря drawer-ът първо).
 */
export default function DraftActsPage() {
  usePageHeader("Проекти на актове", "Обвързване на срещи с публикувани проекти на актове по чл. 11 от Наредбата");
  const { session } = useAuth();
  const actTypeName = useActTypeName();
  const [acts, setActs] = useState([]);
  const [ownMeetings, setOwnMeetings] = useState([]);
  const [query, setQuery] = useState("");
  const [linkFilter, setLinkFilter] = useState("all"); // all | linked | unlinked
  const [draftAct, setDraftAct] = useState({ ...EMPTY_DRAFT_ACT });
  const [showRegisterForm, setShowRegisterForm] = useState(false);
  const [error, setError] = useState(null);
  const [loading, setLoading] = useState(true);
  const [busy, setBusy] = useState(false);

  const [drawerActId, setDrawerActId] = useState(null);
  const [pickerActId, setPickerActId] = useState(null);
  const [pickerOpen, setPickerOpen] = useState(false);
  const [linkBusy, setLinkBusy] = useState(false);
  const [linkError, setLinkError] = useState(null);
  const [toast, setToast] = useState(null);

  function refresh() {
    setLoading(true);
    return Promise.all([draftActs.list(), meetings.list(session.authorityBodyCode)])
      .then(([a, m]) => {
        setActs(a);
        setOwnMeetings(m);
      })
      .catch((err) => setError(err.message))
      .finally(() => setLoading(false));
  }

  useEffect(() => {
    refresh();
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [session.authorityBodyCode]);

  const suggestions = useMemo(() => computeSuggestions(acts, ownMeetings), [acts, ownMeetings]);

  const filteredActs = useMemo(() => {
    return acts
      .filter((a) => matchesActQuery(a, query))
      .filter((a) => {
        if (linkFilter === "linked") return a.linkedMeetingNumbers.length > 0;
        if (linkFilter === "unlinked") return a.linkedMeetingNumbers.length === 0;
        return true;
      });
  }, [acts, query, linkFilter]);

  function updateDraftAct(field, value) {
    setDraftAct((prev) => ({ ...prev, [field]: value }));
  }

  /** Живо търсене в parliament.bg/strategy.bg по въведения идентификатор — същото lookup
   * поведение като DraftActRow в SelfRegistrationPage/AddDraftActsPage/NewMeetingPage. */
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

  async function handleRegister(e) {
    e.preventDefault();
    setBusy(true);
    setError(null);
    try {
      await draftActs.register({
        actType: draftAct.actType,
        identifier: draftAct.actId || null,
        title: draftAct.actDescription || null,
        publicationUrl: draftAct.actLink,
      });
      setDraftAct({ ...EMPTY_DRAFT_ACT });
      setShowRegisterForm(false);
      refresh();
    } catch (err) {
      setError(err.message);
    } finally {
      setBusy(false);
    }
  }

  async function confirmSuggestion(act, meeting) {
    setBusy(true);
    setError(null);
    try {
      await draftActs.linkMeeting(act.id, meeting.meetingNumber);
      refresh();
    } catch (err) {
      setError(err.message);
    } finally {
      setBusy(false);
    }
  }

  const drawerAct = drawerActId ? acts.find((a) => a.id === drawerActId) : null;
  const drawerChainMeetings = drawerAct
    ? sortByDateDesc(
        ownMeetings.filter((m) => drawerAct.linkedMeetingNumbers.includes(m.meetingNumber)),
        (m) => m.meetingDate
      )
    : [];

  function openAct(id) {
    setDrawerActId(id);
    setLinkError(null);
  }
  function closeDrawer() {
    setDrawerActId(null);
    setLinkError(null);
  }

  function openPicker(actId) {
    setPickerActId(actId);
    setLinkError(null);
    setPickerOpen(true);
  }
  function closePicker() {
    setPickerOpen(false);
  }

  async function unlinkMeeting(meetingNumber) {
    if (!drawerAct) return;
    if (!window.confirm("Да разкача ли срещата от този проект на акт? Действието се записва в одитния журнал.")) {
      return;
    }
    setLinkBusy(true);
    setLinkError(null);
    try {
      await draftActs.unlinkMeeting(drawerAct.id, meetingNumber);
      await refresh();
      setToast({ ok: false, message: "Връзката беше премахната." });
    } catch (err) {
      setLinkError(err.message);
    } finally {
      setLinkBusy(false);
    }
  }

  const pickerAct = pickerActId ? acts.find((a) => a.id === pickerActId) : null;
  const pickerCandidates = pickerAct
    ? sortByDateDesc(
        ownMeetings.filter((m) => !pickerAct.linkedMeetingNumbers.includes(m.meetingNumber)),
        (m) => m.meetingDate
      ).map((m) => ({
        id: m.meetingNumber,
        title: `№ ${m.meetingNumber} · ${formatDate(m.meetingDate)}${m.previousMeetingNumber ? ` · верига от ${m.previousMeetingNumber}` : ""}`,
        subtitle: `${m.topic} — ${(m.attendees || []).map((a) => a.fullName).join(", ")}`,
        searchText: [m.meetingNumber, m.topic, ...(m.attendees || []).map((a) => a.fullName)].join(" "),
      }))
    : [];

  /** Ако избраната среща вече е обвързана с ДРУГ проект на акт, предупреждава преди свързването
   * (не е грешка — many-to-many е позволено, но лесно се бърка грешна среща). */
  function confirmMeetingsAlreadyLinkedElsewhere(selectedMeetingNumbers) {
    const conflicts = selectedMeetingNumbers
      .map((mn) => ({ mn, other: acts.find((a) => a.id !== pickerAct.id && a.linkedMeetingNumbers.includes(mn)) }))
      .filter((c) => c.other);
    if (conflicts.length === 0) return true;
    const lines = conflicts.map((c) => `• среща ${c.mn} — вече обвързана с „${actLabel(c.other)}"`).join("\n");
    return window.confirm(
      `Следните срещи вече са обвързани с друг проект на акт:\n${lines}\n\nСвързвам и с този проект на акт?`
    );
  }

  async function confirmLinkMeetings(selectedMeetingNumbers) {
    if (!pickerAct) return;
    if (!confirmMeetingsAlreadyLinkedElsewhere(selectedMeetingNumbers)) return;
    setLinkBusy(true);
    setLinkError(null);
    try {
      await Promise.all(selectedMeetingNumbers.map((mn) => draftActs.linkMeeting(pickerAct.id, mn)));
      await refresh();
      closePicker();
      const repSet = new Set();
      for (const mn of selectedMeetingNumbers) {
        const m = ownMeetings.find((x) => x.meetingNumber === mn);
        (m?.attendees || []).forEach((a) => repSet.add(a.fullName));
      }
      setToast({ ok: true, message: `Свързано успешно. Изпратено уведомление до ${repSet.size} представители на интереси.` });
    } catch (err) {
      setLinkError(err.message);
    } finally {
      setLinkBusy(false);
    }
  }

  return (
    <section>
      {error && <FormError>{error}</FormError>}

      {suggestions.length > 0 && (
        <>
          <h2>Предложени връзки</h2>
          <p className="lead">
            Открити на база сигнатура/номер, посочени при вписване на срещата (стъпка 5 от „Впиши среща"), и вече
            публикувани проекти на актове.
          </p>
          <ul className="suggestion-list-block">
            {suggestions.map(({ act, meeting: m }) => (
              <li key={act.id + m.meetingNumber} className="suggestion-block-item">
                <div>
                  Среща <strong>{m.meetingNumber}</strong> ({formatDate(m.meetingDate)}, тема: „{m.topic}") съвпада с{" "}
                  <strong>{actLabel(act)}</strong>.
                </div>
                <div className="row-actions">
                  <button type="button" className="link-button" onClick={() => openAct(act.id)}>
                    Преглед
                  </button>
                  <button type="button" disabled={busy} onClick={() => confirmSuggestion(act, m)}>
                    Потвърди връзка
                  </button>
                </div>
              </li>
            ))}
          </ul>
        </>
      )}

      <div className="toolbar">
        <div className="filters">
          <div className="search-form" style={{ margin: 0 }}>
            <div className="search-wrap">
              <span className="ic">🔎</span>
              <input
                value={query}
                onChange={(e) => setQuery(e.target.value)}
                placeholder="Търси по идентификатор или наименование..."
              />
            </div>
          </div>
          <select value={linkFilter} onChange={(e) => setLinkFilter(e.target.value)}>
            <option value="all">Всички</option>
            <option value="linked">Свързани с проект</option>
            <option value="unlinked">Не са свързани</option>
          </select>
        </div>
        <button type="button" onClick={() => setShowRegisterForm((v) => !v)}>
          {showRegisterForm ? "Отказ" : "+ Регистрирай проект на акт"}
        </button>
      </div>

      {showRegisterForm && (
        <form className="stacked-form" onSubmit={handleRegister}>
          <fieldset>
            <legend>Проект на акт по чл. 3, ал. 1 ЗППИ</legend>
            <DraftActRow
              d={draftAct}
              onUpdate={updateDraftAct}
              onRemove={() => setDraftAct({ ...EMPTY_DRAFT_ACT })}
              canRemove={Boolean(draftAct.actType || draftAct.actId || draftAct.actDescription)}
              onIdBlur={runActLookup}
              lockDescriptionOnAutoFill
              linkRequired
            />
          </fieldset>
          <button type="submit" disabled={busy || !draftAct.actType}>
            Регистрирай проект
          </button>
        </form>
      )}

      {loading && <p>Зареждане...</p>}

      <div className="card">
        <table className="results-table">
          <thead>
            <tr>
              <th>Вид</th>
              <th>Идентификатор</th>
              <th>Наименование</th>
              <th>Публикация</th>
              <th>Свързани срещи</th>
              <th>Действия</th>
            </tr>
          </thead>
          <tbody>
            {filteredActs.length === 0 && !loading && (
              <tr>
                <td colSpan={6}>Няма проекти на актове, отговарящи на филтъра.</td>
              </tr>
            )}
            {filteredActs.map((a) => (
              <tr key={a.id} className="clickable-row" onClick={() => openAct(a.id)}>
                <td>{actTypeName(a.actType)}</td>
                <td>{a.identifier || "—"}</td>
                <td>{a.title || "—"}</td>
                <td>
                  <a href={a.publicationUrl} target="_blank" rel="noreferrer" onClick={(e) => e.stopPropagation()}>
                    Отвори ↗
                  </a>
                </td>
                <td>
                  {a.linkedMeetingNumbers.length === 0 ? (
                    <span className="badge badge-error">Не е свързан</span>
                  ) : (
                    <span className="badge badge-success">{a.linkedMeetingNumbers.length} срещи</span>
                  )}
                </td>
                <td className="row-actions" onClick={(e) => e.stopPropagation()}>
                  <button
                    type="button"
                    className="icon-button-link"
                    title="Свържи среща"
                    aria-label="Свържи среща"
                    onClick={() => openPicker(a.id)}
                  >
                    <Icon name="link" />
                  </button>
                  <button type="button" className="link-button" onClick={() => openAct(a.id)}>
                    Отпечатък →
                  </button>
                </td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>

      <Modal
        open={Boolean(drawerAct)}
        onClose={closeDrawer}
        title={drawerAct ? drawerAct.id : ""}
        subtitle={drawerAct ? actLabel(drawerAct) : ""}
        footer={
          <>
            <button type="button" className="link-button" onClick={closeDrawer}>
              Затвори
            </button>
            <button type="button" onClick={() => openPicker(drawerAct.id)}>
              🔗 Свържи среща
            </button>
          </>
        }
      >
        {drawerAct && (
          <>
            <div className="field-grid">
              <div className="field">
                <div className="k">Вид</div>
                <div className="v">{actTypeName(drawerAct.actType)}</div>
              </div>
              <div className="field">
                <div className="k">Идентификатор</div>
                <div className="v">{drawerAct.identifier || "—"}</div>
              </div>
              <div className="field">
                <div className="k">Наименование</div>
                <div className="v">{drawerAct.title || "—"}</div>
              </div>
              <div className="field full">
                <div className="k">Страница на публикацията</div>
                <div className="v">
                  <a href={drawerAct.publicationUrl} target="_blank" rel="noreferrer">
                    {drawerAct.publicationUrl}
                  </a>
                </div>
              </div>
            </div>

            <p className="notice notice-info">
              При свързване на нова среща автоматично се изпраща съобщение до всички представители на интереси от
              свързаните срещи, че темата им е станала част от публикувания проект (чл. 11, ал. 2).
            </p>

            <div className="subhead">
              <h3>Законодателен отпечатък — верига от срещи</h3>
            </div>
            {linkError && <FormError>{linkError}</FormError>}
            {drawerChainMeetings.length === 0 ? (
              <div className="empty-note">
                Все още няма свързани срещи. Използвайте „Свържи среща", за да отбележите чии теми са станали част
                от този проект.
              </div>
            ) : (
              <div className="chain">
                {drawerChainMeetings.map((m) => {
                  const linkedAt = (drawerAct.linkedMeetings || []).find(
                    (l) => l.meetingNumber === m.meetingNumber
                  )?.linkedAt;
                  return (
                  <div className="chain-node" key={m.meetingNumber}>
                    <div className="chain-timeline-card">
                      <div className="top">
                        <div>
                          <span className="num">{m.meetingNumber}</span>
                          <div className="date">{formatDate(m.meetingDate)}</div>
                          {linkedAt && <div className="date">Свързан на {formatDate(linkedAt)}</div>}
                        </div>
                        <button
                          type="button"
                          className="remove-row"
                          disabled={linkBusy}
                          onClick={() => unlinkMeeting(m.meetingNumber)}
                        >
                          Разкачи
                        </button>
                      </div>
                      <div className="people">{(m.attendees || []).map((a) => a.fullName).join(", ")}</div>
                      <div className="topic">{m.topic}</div>
                    </div>
                  </div>
                  );
                })}
              </div>
            )}
          </>
        )}
      </Modal>

      {pickerAct && (
        <LinkPickerModal
          open={pickerOpen}
          onClose={closePicker}
          title="Свържи срещи с проект на акт"
          searchPlaceholder="Търси по номер, тема или представител..."
          candidates={pickerCandidates}
          busy={linkBusy}
          onConfirm={confirmLinkMeetings}
          wide
          extraContent={
            <div className="field-grid modal-act-header">
              <div className="field">
                <div className="k">Вид</div>
                <div className="v">{actTypeName(pickerAct.actType)}</div>
              </div>
              <div className="field">
                <div className="k">Идентификатор</div>
                <div className="v">{pickerAct.identifier || "—"}</div>
              </div>
              <div className="field full">
                <div className="k">Наименование</div>
                <div className="v">
                  <a href={pickerAct.publicationUrl} target="_blank" rel="noreferrer">
                    {actLabel(pickerAct)}
                  </a>
                </div>
              </div>
            </div>
          }
          hint={(n, ids) => {
            if (n === 0) return "Изберете поне един запис.";
            const repSet = new Set();
            for (const mn of ids) {
              const m = ownMeetings.find((x) => x.meetingNumber === mn);
              (m?.attendees || []).forEach((a) => repSet.add(a.fullName));
            }
            return `${n} избрани срещи · ще бъдат уведомени ${repSet.size} представители на интереси.`;
          }}
        />
      )}

      <Toast toast={toast} onDismiss={() => setToast(null)} />
    </section>
  );
}
