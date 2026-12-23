import { useEffect, useState } from "react";
import FormError from "../components/FormError";
import { Link, useLocation, useNavigate, useParams } from "react-router-dom";
import { publicPortal } from "../api/publicPortal";
import { formatDate, sortByDateDesc } from "../utils/dateFormat";
import { useNomenclatureName } from "../hooks/useNomenclatureName";
import { useAuthorityBodyName } from "../hooks/useAuthorityBodyName";
import { copyText } from "../utils/copyText";
import Icon from "../components/Icon";
import StatusBadge from "../components/StatusBadge";

const STATUS_LABELS = {
  REGISTERED: "Вписан",
  DEREGISTERED: "Заличен",
};

/**
 * История на партидата — само правно значимите събития (бекендът вече филтрира);
 * подредени по дата. Непознат код не се показва.
 */
const HISTORY_EVENT_META = {
  RegistryRecordSubmitted: { label: "Подадено заявление за вписване", icon: "send" },
  RegistryRecordRegistered: { label: "Вписване в регистъра", icon: "id" },
  ParticularsChanged: { label: "Промяна на обстоятелства", icon: "history" },
  DraftActsAdded: { label: "Добавени проекти на актове", icon: "doc" },
  RegistryRecordDeregistered: { label: "Заличаване на вписването", icon: "history" },
};

function CopyButton({ value }) {
  // null | "ok" | "fail" — „Копирано" само при реален успех.
  const [copied, setCopied] = useState(null);
  return (
    <button
      type="button"
      className="copy-btn"
      onClick={async () => {
        setCopied((await copyText(value)) ? "ok" : "fail");
        setTimeout(() => setCopied(null), 1500);
      }}
      aria-label={copied === "ok" ? "Копирано" : `Копирай ${value}`}
    >
      <Icon name={copied === "ok" ? "badgeCheck" : "copy"} size={12} />
      {copied === "ok" ? "Копирано ✓" : copied === "fail" ? "Неуспешно" : "Копирай"}
    </button>
  );
}

export default function RegistryEntryDetailPage() {
  const { number } = useParams();
  const navigate = useNavigate();
  const location = useLocation();
  // Отворена от търсене — „назад" към същите резултати (критериите са в адреса им).
  const fromSearch = location.state?.from;
  const [entry, setEntry] = useState(null);
  const [history, setHistory] = useState([]);
  const [relatedMeetings, setRelatedMeetings] = useState([]);
  const [error, setError] = useState(null);
  const [loading, setLoading] = useState(true);
  const policyAreaName = useNomenclatureName("POLICYAREAS");
  const areaOfInterestName = useNomenclatureName("AREAOFINTEREST");
  const authorityBodyName = useAuthorityBodyName();

  useEffect(() => {
    let cancelled = false;
    setLoading(true);
    setError(null);
    Promise.all([
      publicPortal.byRegistrationNumber(number),
      publicPortal.history(number),
      publicPortal.meetingsForEntry(number),
    ])
      .then(([entries, historyEntries, meetingEntries]) => {
        if (cancelled) return;
        setEntry(entries[0] || null);
        setHistory(historyEntries);
        setRelatedMeetings(meetingEntries);
      })
      .catch((err) => !cancelled && setError(err.message))
      .finally(() => !cancelled && setLoading(false));
    return () => {
      cancelled = true;
    };
  }, [number]);

  if (loading) return <p>Зареждане…</p>;
  if (error || !entry) {
    return (
      <FormError>
        {error || "Партидата не е намерена."}
      </FormError>
    );
  }

  const shownHistory = sortByDateDesc(
    history.filter((h) => HISTORY_EVENT_META[h.eventType]),
    (h) => h.occurredAt,
  );
  const sortedMeetings = sortByDateDesc(relatedMeetings, (m) => m.meetingDate);

  return (
    <section>
      <p className="breadcrumb">
        <Link to={fromSearch || "/search"} state={location.state?.fromState}>
          <Icon name="chevron" size={13} className="flip" />
          {fromSearch ? "Обратно към резултатите" : "Справка в регистъра"}
        </Link>
      </p>

      <div className="detail-head">
        <div>
          <h1>{entry.name}</h1>
          <div className="detail-regnum-row">
            <span className="detail-regnum">{entry.registrationNumber}</span>
            <CopyButton value={entry.registrationNumber} />
          </div>
        </div>
        <StatusBadge
          label={STATUS_LABELS[entry.status] || entry.status}
          tone={entry.status === "REGISTERED" ? "success" : "neutral"}
        />
      </div>

      {entry.status === "DEREGISTERED" && (
        <p className="notice" role="status">
          Вписването е заличено{entry.deregisteredAt ? ` на ${formatDate(entry.deregisteredAt)}` : ""}. Номерът не може
          да се посочва за срещи след тази дата; историческите срещи остават свързани с партидата.
        </p>
      )}

      <div className="detail-grid">
        <div>
          <div className="card registry-detail-card">
            <h2>
              <Icon name="id" size={16} />
              Идентификация
            </h2>
            {entry.registrationCode && (
              <div className="detail-row">
                <span className="k">ЕИК</span>
                <span className="v">{entry.registrationCode}</span>
              </div>
            )}
            {entry.representatives?.length > 0 && (
              <div className="detail-row">
                <span className="k">Представители</span>
                <span className="v">{entry.representatives.join(", ")}</span>
              </div>
            )}
            {entry.registeredAt && (
              <div className="detail-row">
                <span className="k">Дата на вписване</span>
                <span className="v">{formatDate(entry.registeredAt)}</span>
              </div>
            )}
            {entry.previousRegistrationNumbers?.length > 0 && (
              <div className="detail-row">
                <span className="k">Предишно вписване</span>
                <span className="v">
                  {entry.previousRegistrationNumbers.map((n, i) => (
                    <span key={n}>
                      {i > 0 && ", "}
                      <Link to={`/registry/${n}`}>№ {n}</Link>
                    </span>
                  ))}
                </span>
              </div>
            )}
            <div className="detail-row">
              <span className="k">Възмездност</span>
              <span className="v">{entry.compensated ? "Възмездно" : "Безвъзмездно"}</span>
            </div>
            {entry.compensated && entry.principalName && (
              <div className="detail-row">
                <span className="k">Възложител</span>
                {/* ЕИК/държава само за ЮЛ — за ФЛ бекендът не връща идентификатор (лични данни). */}
                <span className="v">
                  {entry.principalName}
                  {entry.principalRegistrationCode ? ` (ЕИК ${entry.principalRegistrationCode})` : ""}
                  {entry.principalCountry ? `, ${entry.principalCountry}` : ""}
                </span>
              </div>
            )}
          </div>

          <div className="card registry-detail-card">
            <h2>
              <Icon name="tag" size={16} />
              Сфери на дейност
            </h2>
            <div className="chip-list">
              {(entry.policyAreaCodes || []).map((code) => (
                <span key={code} className="chip">
                  {policyAreaName(code)}
                </span>
              ))}
            </div>
          </div>

          <div className="card registry-detail-card">
            <h2>
              <Icon name="target" size={16} />
              Област на интерес
            </h2>
            <div className="chip-list">
              {(entry.areaOfInterestCodes || []).map((code) => (
                <span key={code} className="chip">
                  {areaOfInterestName(code)}
                </span>
              ))}
            </div>
          </div>

          <div className="card registry-detail-card">
            <h2>
              <Icon name="doc" size={16} />
              Декларирани проекти на актове
            </h2>
            {(entry.declaredDraftActs || []).length === 0 && (
              <p className="muted">Няма декларирани проекти на актове.</p>
            )}
            {(entry.declaredDraftActs || []).map((d, i) => (
              <div className="declared-act" key={i}>
                <div>
                  {d.description}
                  {d.actId ? ` (${d.actId})` : ""}
                  {d.actLink && (
                    <>
                      {" "}
                      <a href={d.actLink} target="_blank" rel="noreferrer">
                        връзка
                      </a>
                    </>
                  )}
                </div>
                {d.declaredAt && <div className="declared-act-date">Деклариран на {formatDate(d.declaredAt)}</div>}
              </div>
            ))}
          </div>
        </div>

        <div>
          <div className="card registry-detail-card">
            <h2>
              <Icon name="history" size={16} />
              История
            </h2>
            {shownHistory.length === 0 && <p className="muted">Няма записана история.</p>}
            <div className="timeline">
              {shownHistory.map((h, i) => {
                const meta = HISTORY_EVENT_META[h.eventType];
                return (
                  <div className="timeline-item" key={i}>
                    <span className="timeline-icon">
                      <Icon name={meta.icon} size={13} />
                    </span>
                    <div className="timeline-date">{formatDate(h.occurredAt)}</div>
                    <div className="timeline-title">{meta.label}</div>
                  </div>
                );
              })}
            </div>
          </div>

          <div className="card registry-detail-card">
            <h2>
              <Icon name="people" size={16} />
              Срещи с участие
            </h2>
            {sortedMeetings.length === 0 && <p className="muted">Няма регистрирани срещи.</p>}
            {sortedMeetings.map((m) => {
              const open = () =>
                navigate(`/calendar/meetings/${encodeURIComponent(m.meetingNumber)}`, {
                  state: { from: location.pathname, fromLabel: entry.name },
                });
              return (
                <div
                  className="detail-meeting"
                  key={m.meetingNumber}
                  role="button"
                  tabIndex={0}
                  aria-label={`Отвори среща: ${m.topic}`}
                  onClick={open}
                  onKeyDown={(e) => {
                    if (e.key === "Enter" || e.key === " ") {
                      e.preventDefault();
                      open();
                    }
                  }}
                >
                  <span className="m-topic">
                    <Icon name="calendar" size={15} />
                    <span>
                      {m.topic}
                      <span className="m-body">{authorityBodyName(m.authorityBodyCode)}</span>
                    </span>
                  </span>
                  <span className="m-date">{formatDate(m.meetingDate)}</span>
                </div>
              );
            })}
          </div>
        </div>
      </div>
    </section>
  );
}
