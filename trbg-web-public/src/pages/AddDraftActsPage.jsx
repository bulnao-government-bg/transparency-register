import { useEffect, useMemo, useRef, useState } from "react";
import FormError from "../components/FormError";
import { Link, useParams } from "react-router-dom";
import { registryRecords } from "../api/registryRecords";
import { registryLookups } from "../api/registryLookups";
import DraftActRow from "../components/DraftActRow";
import { applyBulgarianValidationMessages } from "../utils/bgValidation";
import { ACT_TYPE_CONSULTATION, ACT_TYPE_PARLIAMENT_SIGNATURE } from "../utils/actIdentifierMask";
import { formatDate, sortByDateDesc } from "../utils/dateFormat";
import { useActTypeName } from "../hooks/useActTypeName";
import { usePageHeader } from "../components/PageHeaderContext";

const EMPTY_DRAFT_ACT = { actType: "", actId: "", actLink: "", actDescription: "" };

/** Търсене в "Вече декларирани" по вид/идентификатор/описание. */
function matchesQuery(d, query) {
  const q = query.trim().toLowerCase();
  if (!q) return true;
  return [d.actType, d.actId, d.actDescription].filter(Boolean).some((f) => f.toLowerCase().includes(q));
}

/**
 * Self-service подаване на данни за проекти на актове по чл. 3, ал. 1 ЗППИ към вече
 * вписана партида — добавя към вече декларираните при първоначалната регистрация записи,
 * не ги замества (виж RegistryRecord.addDraftActs).
 */
export default function AddDraftActsPage() {
  const { id } = useParams();
  const actTypeName = useActTypeName();
  usePageHeader("Проекти на актове", "Добавяне на нови проекти на актове по чл. 3, ал. 1 ЗППИ");
  const [record, setRecord] = useState(null);
  const [existing, setExisting] = useState([]);
  const [query, setQuery] = useState("");
  const [draftActs, setDraftActs] = useState([{ ...EMPTY_DRAFT_ACT }]);
  const [loading, setLoading] = useState(true);
  const [submitting, setSubmitting] = useState(false);
  const [error, setError] = useState(null);
  const [saved, setSaved] = useState(false);
  const formRef = useRef(null);
  useEffect(() => applyBulgarianValidationMessages(formRef.current), [draftActs]);

  useEffect(() => {
    registryRecords
      .findById(id)
      .then((r) => {
        setRecord(r);
        setExisting(r.draftActs || []);
      })
      .catch((err) => setError(err.message))
      .finally(() => setLoading(false));
  }, [id]);

  const filteredExisting = useMemo(
    () => sortByDateDesc(existing.filter((d) => matchesQuery(d, query)), (d) => d.declaredAt),
    [existing, query]
  );

  function updateDraftAct(index, field, value) {
    setDraftActs((prev) => prev.map((d, i) => (i === index ? { ...d, [field]: value } : d)));
  }

  async function lookupConsultation(index) {
    await runActLookup(index, () => registryLookups.publicConsultation(draftActs[index].actId));
  }

  async function lookupParliamentBill(index) {
    await runActLookup(index, () => registryLookups.parliamentBill(draftActs[index].actId));
  }

  async function runActLookup(index, fetchResult) {
    const act = draftActs[index];
    if (!act.actId) {
      return;
    }
    updateDraftAct(index, "lookupState", "loading");
    // Само за реда със същия вид и номер — отговор, изпреварен от редакция, не се прилага.
    const apply = (patch) =>
      setDraftActs((prev) =>
        prev.map((d, i) => (i === index && d.actType === act.actType && d.actId === act.actId ? { ...d, ...patch } : d))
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

  async function handleSubmit(e) {
    e.preventDefault();
    setError(null);
    const payload = draftActs
      .filter((d) => d.actType && d.actDescription.trim())
      .map((d) => ({
        actType: d.actType,
        actId: d.actId || null,
        actLink: d.actLink || null,
        actDescription: d.actDescription,
      }));
    if (payload.length === 0) {
      setError("Добавете поне един проект на акт (вид и допълнителна информация).");
      return;
    }
    setSubmitting(true);
    try {
      await registryRecords.addDraftActs(id, { draftActs: payload });
      setSaved(true);
    } catch (err) {
      setError(err.message);
    } finally {
      setSubmitting(false);
    }
  }

  if (loading) {
    return (
      <section>
        <p>Зареждане…</p>
      </section>
    );
  }

  if (error && !record) {
    return (
      <section>
        <FormError>
          {error}
        </FormError>
      </section>
    );
  }

  if (saved) {
    return (
      <section className="narrow">
        <p className="notice">Новите проекти на актове са добавени към партидата.</p>
        <Link to="/account/registrations" className="button-link">
          Обратно към моите регистрации
        </Link>
      </section>
    );
  }

  return (
    <section>
      <p className="lead">
        Партида {record.registrationNumber || record.id}. Добавете нови проекти на актове по чл. 3, ал. 1 ЗППИ, по
        които сега осъществявате представителство на интереси — вече декларираните при регистрацията остават.
      </p>

      <h2>Нови проекти на актове</h2>
      <form ref={formRef} className="stacked-form" onSubmit={handleSubmit}>
        <fieldset>
          <legend>Проекти на актове по чл. 3, ал. 1 ЗППИ</legend>
          {draftActs.map((d, i) => (
            <DraftActRow
              key={i}
              d={d}
              onUpdate={(field, value) => updateDraftAct(i, field, value)}
              onRemove={() => setDraftActs(draftActs.filter((_, idx) => idx !== i))}
              canRemove={draftActs.length > 1}
              onIdBlur={() => {
                if (d.actType === ACT_TYPE_CONSULTATION) lookupConsultation(i);
                if (d.actType === ACT_TYPE_PARLIAMENT_SIGNATURE) lookupParliamentBill(i);
              }}
            />
          ))}
          <button
            type="button"
            className="add-row-button"
            onClick={() => setDraftActs([...draftActs, { ...EMPTY_DRAFT_ACT }])}
          >
            + Добави още проект на акт
          </button>
        </fieldset>

        {error && (
          <FormError>
            {error}
          </FormError>
        )}
        <button type="submit" disabled={submitting}>
          {submitting ? "Изпращане…" : "Запази новите проекти на актове"}
        </button>
      </form>

      {existing.length > 0 && (
        <>
          <h2>Вече декларирани</h2>
          <div className="search-form">
            <div className="search-wrap">
              <span className="ic" aria-hidden="true">
                🔎
              </span>
              <input
                value={query}
                onChange={(e) => setQuery(e.target.value)}
                placeholder="Търси по вид, идентификатор или описание..."
                aria-label="Търсене на вече декларирани проекти на актове"
              />
            </div>
          </div>
          <div className="card">
          <table className="results-table">
            <thead>
              <tr>
                <th>Вид</th>
                <th>Идентификатор</th>
                <th>Описание</th>
                <th>Дата на вписване</th>
              </tr>
            </thead>
            <tbody>
              {filteredExisting.length === 0 && (
                <tr>
                  <td colSpan={4}>Няма съвпадения.</td>
                </tr>
              )}
              {filteredExisting.map((d, i) => (
                <tr key={i}>
                  <td>{actTypeName(d.actType)}</td>
                  <td>
                    {d.actId ? (
                      d.actLink ? (
                        <a href={d.actLink} target="_blank" rel="noreferrer">
                          {d.actId}
                        </a>
                      ) : (
                        d.actId
                      )
                    ) : (
                      "—"
                    )}
                  </td>
                  <td>{d.actDescription}</td>
                  <td>{d.declaredAt ? formatDate(d.declaredAt) : "—"}</td>
                </tr>
              ))}
            </tbody>
          </table>
          </div>
        </>
      )}
    </section>
  );
}
