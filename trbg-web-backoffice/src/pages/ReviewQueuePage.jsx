import { useEffect, useRef, useState } from "react";
import FormError from "../components/FormError";
import { Link } from "react-router-dom";
import { reviewQueue } from "../api/reviewQueue";
import { formatDate } from "../utils/dateFormat";
import { ENTRY_TYPE_SHORT, STATUS_LABELS, STATUS_TONE } from "../utils/registryLabels";
import DeclarationDocuments from "../components/DeclarationDocuments";
import DeadlineChip from "../components/DeadlineChip";
import StatusBadge from "../components/StatusBadge";
import ReasonModal from "../components/ReasonModal";
import ConfirmModal from "../components/ConfirmModal";

function QueueTable({
  title,
  items,
  onApprove,
  onRequestCorrections,
  showActions,
}) {
  return (
    <>
      <h2>{title}</h2>
      <div className="card">
      <table className="results-table">
        <thead>
          <tr>
            <th>Вид</th>
            <th>Представител на интереси</th>
            <th>Статус</th>
            <th>От</th>
            <th>Срок</th>
            <th>Остава</th>
            <th>Документи</th>
            {showActions && <th>Действия</th>}
          </tr>
        </thead>
        <tbody>
          {items.length === 0 && (
            <tr>
              <td colSpan={showActions ? 8 : 7}>Няма записи.</td>
            </tr>
          )}
          {items.map((item) => (
            <tr key={item.registryRecordId}>
              <td>{ENTRY_TYPE_SHORT[item.entryType] || item.entryType}</td>
              <td>
                <Link to={`/registry-records/${item.registryRecordId}`}>
                  {item.name || "—"}
                </Link>
              </td>
              <td>
                <StatusBadge label={STATUS_LABELS[item.status] || item.status} tone={STATUS_TONE[item.status]} />
              </td>
              <td>{formatDate(item.statusSince)}</td>
              <td>{formatDate(item.deadline)}</td>
              <td>
                <DeadlineChip deadline={item.deadline} />
              </td>
              <td>
                <DeclarationDocuments registryRecordId={item.registryRecordId} />
              </td>
              {showActions && (
                <td className="row-actions">
                  <button type="button" onClick={() => onApprove(item.registryRecordId)}>
                    Одобри
                  </button>
                  <button type="button" onClick={() => onRequestCorrections(item.registryRecordId)}>
                    Указания
                  </button>
                </td>
              )}
            </tr>
          ))}
        </tbody>
      </table>
      </div>
    </>
  );
}

const DEREGISTRATION_STATUS = {
  UNDER_REVIEW: { label: "В процес на проверка", tone: "warning" },
  CORRECTIONS_REQUESTED: { label: "Указани нередовности", tone: "warning" },
};

/** Заявления за заличаване по чл. 16, ал. 1 ЗППИ — партидата остава вписана до решението. */
function DeregistrationTable({ items, onApprove, onRequestCorrections }) {
  return (
    <>
      <h2>Заявления за заличаване</h2>
      <div className="card">
        <table className="results-table">
          <thead>
            <tr>
              <th>Партида</th>
              <th>Статус на заявлението</th>
              <th>Основание за проверка</th>
              <th>Срок</th>
              <th>Остава</th>
              <th>Документи</th>
              <th>Действия</th>
            </tr>
          </thead>
          <tbody>
            {items.length === 0 && (
              <tr>
                <td colSpan={7}>Няма записи.</td>
              </tr>
            )}
            {items.map((item) => (
              <tr key={item.requestId}>
                <td>
                  <Link to={`/registry-records/${item.registryRecordId}`}>{item.name || "—"}</Link>
                  <div className="muted mono">{item.registrationNumber}</div>
                </td>
                <td>
                  <StatusBadge
                    label={DEREGISTRATION_STATUS[item.status]?.label || item.status}
                    tone={DEREGISTRATION_STATUS[item.status]?.tone}
                  />
                </td>
                <td>{item.reviewNote || "—"}</td>
                <td>{formatDate(item.deadline)}</td>
                <td>
                  <DeadlineChip deadline={item.deadline} />
                </td>
                <td>
                  <DeclarationDocuments deregistrationRequestId={item.requestId} />
                </td>
                <td className="row-actions">
                  {item.status === "UNDER_REVIEW" && (
                    <>
                      <button type="button" className="button-danger" onClick={() => onApprove(item)}>
                        Заличи
                      </button>
                      <button type="button" onClick={() => onRequestCorrections(item)}>
                        Указания
                      </button>
                    </>
                  )}
                </td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>
    </>
  );
}

export default function ReviewQueuePage() {
  const [queue, setQueue] = useState({ awaitingReview: [], awaitingCorrections: [], deregistrationRequests: [] });
  const [error, setError] = useState(null);
  const [loading, setLoading] = useState(true);
  const [busy, setBusy] = useState(false);
  // За модала с преглед на текста за указания — { id }.
  const [reasonPrompt, setReasonPrompt] = useState(null);
  // Грешката от изпращането на указания се показва в самия модал — страницата е зад него.
  const [reasonError, setReasonError] = useState(null);
  // За стилизираното да/не потвърждение — { title, message, confirmLabel, danger, onConfirm }.
  const [confirmPrompt, setConfirmPrompt] = useState(null);
  // Обявява резултата от последното ред-действие и връща фокуса върху заглавието, вместо
  // да го оставя "увиснал" върху ред, изчезнал от DOM-а след refresh() — служител, обработващ
  // опашката с клавиатура, не губи ориентация след всяко Одобри/Указания.
  const [statusMessage, setStatusMessage] = useState(null);
  const headingRef = useRef(null);

  function refresh() {
    setLoading(true);
    reviewQueue
      .list()
      .then(setQueue)
      .catch((err) => setError(err.message))
      .finally(() => setLoading(false));
  }

  useEffect(refresh, []);

  function announce(message) {
    setStatusMessage(message);
    headingRef.current?.focus();
  }

  function handleApprove(id) {
    setConfirmPrompt({
      title: "Одобряване на партида",
      message: "Сигурни ли сте, че искате да одобрите тази партида? Партидата се вписва в регистъра.",
      confirmLabel: "Одобри",
      onConfirm: async () => {
        setBusy(true); // изключва бутона — втори клик не праща втора заявка
        setError(null);
        try {
          await reviewQueue.approve(id);
          refresh();
          announce(`Партида ${id.substring(0, 8)}… е одобрена.`);
        } catch (err) {
          setError(err.message);
        } finally {
          setConfirmPrompt(null);
          setBusy(false);
        }
      },
    });
  }

  function openReasonPrompt(prompt) {
    setReasonError(null);
    setReasonPrompt(prompt);
  }

  function handleRequestCorrections(id) {
    openReasonPrompt({ id });
  }

  function handleApproveDeregistration(item) {
    setConfirmPrompt({
      title: "Заличаване на вписването",
      message: `Партида ${item.registrationNumber} ще бъде заличена по заявление на представителя на интереси. Действието е необратимо.`,
      confirmLabel: "Заличи",
      danger: true,
      onConfirm: async () => {
        setBusy(true); // изключва бутона — втори клик не праща втора заявка
        setError(null);
        try {
          await reviewQueue.approveDeregistration(item.requestId);
          refresh();
          announce(`Партида ${item.registrationNumber} е заличена.`);
        } catch (err) {
          setError(err.message);
        } finally {
          setConfirmPrompt(null);
          setBusy(false);
        }
      },
    });
  }

  async function submitReasonPrompt(text) {
    const { id, deregistration } = reasonPrompt;
    setBusy(true);
    setError(null);
    setReasonError(null);
    try {
      if (deregistration) {
        await reviewQueue.requestDeregistrationCorrections(id, text);
        announce("Указанията по заявлението за заличаване са изпратени.");
      } else {
        await reviewQueue.requestCorrections(id, text);
        announce(`Указанията за партида ${id.substring(0, 8)}… са изпратени.`);
      }
      setReasonPrompt(null);
      refresh();
    } catch (err) {
      setReasonError(err.message);
    } finally {
      setBusy(false);
    }
  }

  function handleEnforceDeadlines() {
    setConfirmPrompt({
      title: "Прилагане на 7-дневните срокове",
      message:
        "Партидите с изтекъл срок за отстраняване на нередовности ще бъдат служебно заличени, а заявленията за заличаване с изтекли указания отпадат. Действието е необратимо.",
      confirmLabel: "Приложи сроковете",
      danger: true,
      onConfirm: enforceDeadlines,
    });
  }

  async function enforceDeadlines() {
    setConfirmPrompt(null);
    setBusy(true);
    setError(null);
    try {
      const result = await reviewQueue.enforceDeadlines();
      refresh();
      announce(
        `Служебно заличени партиди: ${result.deletedCount}. Отпаднали заявления за заличаване: ${result.expiredDeregistrationRequests ?? 0}.`,
      );
    } catch (err) {
      setError(err.message);
    } finally {
      setBusy(false);
    }
  }

  return (
    <section>
      <h1 ref={headingRef} tabIndex={-1}>
        Работен списък
      </h1>
      <div className="toolbar">
        <button type="button" className="button-danger" onClick={handleEnforceDeadlines} disabled={busy}>
          Приложи 7-дневните срокове
        </button>
      </div>

      {statusMessage && (
        <p className="notice" role="status" aria-live="polite">
          {statusMessage}
        </p>
      )}
      {error && (
        <FormError>
          {error}
        </FormError>
      )}
      {loading ? (
        <p>Зареждане…</p>
      ) : (
        <>
          <QueueTable
            title="За проверка"
            items={queue.awaitingReview}
            onApprove={handleApprove}
            onRequestCorrections={handleRequestCorrections}
            showActions
          />
          <QueueTable
            title="Чакащи отстраняване на нередовности"
            items={queue.awaitingCorrections}
          />
          <DeregistrationTable
            items={queue.deregistrationRequests || []}
            onApprove={handleApproveDeregistration}
            onRequestCorrections={(item) => openReasonPrompt({ id: item.requestId, deregistration: true })}
          />
        </>
      )}

      <ReasonModal
        open={Boolean(reasonPrompt)}
        title="Указания за отстраняване на нередовности"
        label="Указания"
        placeholder="Опишете какво трябва да се отстрани…"
        confirmLabel="Изпрати указания"
        busy={busy}
        error={reasonError}
        onCancel={() => setReasonPrompt(null)}
        onConfirm={submitReasonPrompt}
      />
      <ConfirmModal
        open={Boolean(confirmPrompt)}
        title={confirmPrompt?.title}
        message={confirmPrompt?.message}
        confirmLabel={confirmPrompt?.confirmLabel}
        danger={confirmPrompt?.danger}
        busy={busy}
        onCancel={() => setConfirmPrompt(null)}
        onConfirm={confirmPrompt?.onConfirm}
      />
    </section>
  );
}
