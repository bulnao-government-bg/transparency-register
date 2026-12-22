import { useEffect, useState } from "react";
import FormError from "../components/FormError";
import { Link } from "react-router-dom";
import { registryRecords } from "../api/registryRecords";
import { usePageHeader } from "../components/PageHeaderContext";
import StatusBadge from "../components/StatusBadge";
import Icon from "../components/Icon";
import ConfirmModal from "../components/ConfirmModal";

const ENTRY_TYPE_LABELS = {
  NATURAL_PERSON: "Физическо лице",
  LEGAL_ENTITY: "Юридическо лице",
};

const STATUS_LABELS = {
  DRAFT: "Недовършена — чака декларация",
  SUBMITTED: "Заявена",
  UNDER_REVIEW: "В процес на проверка",
  CORRECTIONS_REQUESTED: "Указани нередовности",
  REGISTERED: "Вписана",
  SUBMISSION_DATA_DELETED: "Заличени заявени данни",
  DEREGISTERED: "Заличена",
};

const STATUS_TONE = {
  DRAFT: "neutral",
  SUBMITTED: "info",
  UNDER_REVIEW: "warning",
  CORRECTIONS_REQUESTED: "warning",
  REGISTERED: "success",
  SUBMISSION_DATA_DELETED: "error",
  DEREGISTERED: "error",
};

const PAGE_SIZE = 15;

export default function MyRegistrationsPage() {
  usePageHeader("Моите регистрации", "Партиди и техния статус");
  const [list, setList] = useState([]);
  const [error, setError] = useState(null);
  const [loading, setLoading] = useState(true);
  const [page, setPage] = useState(0);
  const [discardTarget, setDiscardTarget] = useState(null); // { id, displayName }
  const [discarding, setDiscarding] = useState(false);

  useEffect(() => {
    registryRecords
      .findMine()
      .then(setList)
      .catch((err) => setError(err.message))
      .finally(() => setLoading(false));
  }, []);

  const pageCount = Math.max(1, Math.ceil(list.length / PAGE_SIZE));
  const currentPage = Math.min(page, pageCount - 1);
  const visible = list.slice(currentPage * PAGE_SIZE, currentPage * PAGE_SIZE + PAGE_SIZE);

  async function confirmDiscard() {
    setDiscarding(true);
    setError(null);
    try {
      await registryRecords.discardDraft(discardTarget.id);
      setList((prev) => prev.filter((r) => r.id !== discardTarget.id));
      setDiscardTarget(null);
    } catch (err) {
      setError(err.message);
    } finally {
      setDiscarding(false);
    }
  }

  return (
    <section>
      <div className="toolbar">
        <p className="lead" style={{ margin: 0 }}>
          Партиди, до които имате достъп — вписани от Вашия акаунт или такива, в които
          участвате като лице или представител — и статусът им по чл. 7, ал. 4 от Наредбата.
        </p>
        <Link to="/account/register" className="button-link">
          + Нова регистрация
        </Link>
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
            <th>Наименование</th>
            <th>Вид</th>
            <th>Статус</th>
            <th>Рег. номер</th>
            <th>Действия</th>
          </tr>
        </thead>
        <tbody>
          {list.length === 0 && !loading && (
            <tr>
              <td colSpan={5}>Нямате регистрации.</td>
            </tr>
          )}
          {visible.map((r) => (
            <tr key={r.id}>
              <td>
                {r.displayName || "—"}
                {r.relationship === "REPRESENTATIVE" && (
                  <>
                    <br />
                    <StatusBadge label="Партида, в която сте представител" tone="info" />
                  </>
                )}
              </td>
              <td>{ENTRY_TYPE_LABELS[r.entryType] || r.entryType}</td>
              <td>
                <StatusBadge label={STATUS_LABELS[r.status] || r.status} tone={STATUS_TONE[r.status]} />
              </td>
              <td className="mono">{r.registrationNumber || "—"}</td>
              <td className="row-actions">
                {r.status === "DRAFT" && (
                  <Link to={`/account/register/${r.id}`} className="button-link">
                    Подай декларация
                  </Link>
                )}
                {r.status === "CORRECTIONS_REQUESTED" && (
                  <Link to={`/account/register/${r.id}`} className="button-link">
                    Коригирай и подай наново
                  </Link>
                )}
                {r.status !== "DRAFT" && (
                  <Link
                    to={`/account/registrations/${r.id}`}
                    className="icon-button-link"
                    title="Преглед"
                    aria-label="Преглед"
                  >
                    <Icon name="eye" />
                  </Link>
                )}
                {r.status === "REGISTERED" && (
                  <>
                    <Link
                      to={`/account/registrations/${r.id}/particulars`}
                      className="icon-button-link"
                      title="Промяна на обстоятелства"
                      aria-label="Промяна на обстоятелства"
                    >
                      <Icon name="edit" />
                    </Link>
                    <Link
                      to={`/account/registrations/${r.id}/draft-acts`}
                      className="icon-button-link"
                      title="Проекти на актове"
                      aria-label="Проекти на актове"
                    >
                      <Icon name="doc" />
                    </Link>
                  </>
                )}
                {r.status === "DRAFT" && r.relationship !== "REPRESENTATIVE" && (
                  <button
                    type="button"
                    className="icon-button-link"
                    title="Изтрий черновата"
                    aria-label="Изтрий черновата"
                    onClick={() => setDiscardTarget({ id: r.id, displayName: r.displayName })}
                  >
                    <Icon name="ban" />
                  </button>
                )}
              </td>
            </tr>
          ))}
        </tbody>
      </table>
      </div>

      {pageCount > 1 && (
        <nav className="pagination" aria-label="Странициране на регистрациите">
          <button
            type="button"
            className="page-btn"
            disabled={currentPage === 0}
            onClick={() => setPage(currentPage - 1)}
            aria-label="Предишна страница"
          >
            <Icon name="chevron" size={14} className="flip" />
          </button>
          <span style={{ fontSize: "0.85rem", color: "var(--color-muted)", padding: "0 0.5rem" }}>
            Страница {currentPage + 1} от {pageCount}
          </span>
          <button
            type="button"
            className="page-btn"
            disabled={currentPage >= pageCount - 1}
            onClick={() => setPage(currentPage + 1)}
            aria-label="Следваща страница"
          >
            <Icon name="chevron" size={14} />
          </button>
        </nav>
      )}

      <ConfirmModal
        open={Boolean(discardTarget)}
        title="Изтриване на чернова"
        message={`Черновата „${discardTarget?.displayName || "без име"}" ще бъде изтрита. Действието е необратимо, но можете да започнете нова регистрация по всяко време.`}
        confirmLabel="Изтрий черновата"
        danger
        busy={discarding}
        onCancel={() => setDiscardTarget(null)}
        onConfirm={confirmDiscard}
      />
    </section>
  );
}
