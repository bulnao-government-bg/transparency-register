import { useEffect, useState } from "react";
import FormError from "../components/FormError";
import { useSearchParams } from "react-router-dom";
import { adminNomenclatures } from "../api/adminNomenclatures";
import { formatDate, todayIso } from "../utils/dateFormat";
import DateInput from "../components/DateInput";

function ValuesTable({ items, onDeactivate, onReorder, busy }) {
  const today = todayIso();
  const sorted = [...items].sort((a, b) => a.sortOrder - b.sortOrder || a.name.localeCompare(b.name));
  return (
    <div className="card">
    <table className="results-table">
      <thead>
        <tr>
          <th>Ред</th>
          <th>Код</th>
          <th>Наименование</th>
          <th>Валидна от</th>
          <th>Валидна до</th>
          <th>Статус</th>
          <th>Действия</th>
        </tr>
      </thead>
      <tbody>
        {sorted.length === 0 && (
          <tr>
            <td colSpan={7}>Няма стойности за тази номенклатура.</td>
          </tr>
        )}
        {sorted.map((v) => {
          const active = !v.validUntil || v.validUntil > today;
          return (
            <tr key={v.id}>
              <td>
                <input
                  type="number"
                  className="sort-order-input"
                  aria-label={`Ред за ${v.name}`}
                  defaultValue={v.sortOrder}
                  disabled={busy}
                  onBlur={(e) => {
                    const next = Number(e.target.value);
                    if (Number.isFinite(next) && next !== v.sortOrder) onReorder(v.id, next);
                  }}
                />
              </td>
              <td>{v.code}</td>
              <td>{v.name}</td>
              <td>{formatDate(v.validFrom)}</td>
              <td>{v.validUntil ? formatDate(v.validUntil) : "—"}</td>
              <td>{active ? "Активна" : "Деактивирана"}</td>
              <td className="row-actions">
                {active && (
                  <button type="button" disabled={busy} onClick={() => onDeactivate(v.id)}>
                    Деактивирай
                  </button>
                )}
              </td>
            </tr>
          );
        })}
      </tbody>
    </table>
    </div>
  );
}

function AddValueForm({ onSubmit, busy }) {
  const [form, setForm] = useState({ code: "", name: "", validFrom: "" });

  function update(field) {
    return (e) => setForm((f) => ({ ...f, [field]: e.target.value }));
  }

  async function handleSubmit(e) {
    e.preventDefault();
    if (await onSubmit({ ...form, validFrom: form.validFrom || null })) {
      setForm({ code: "", name: "", validFrom: "" });
    }
  }

  return (
    <form onSubmit={handleSubmit} className="search-form">
      <input
        placeholder="Код"
        aria-label="Код"
        spellCheck={false}
        value={form.code}
        onChange={update("code")}
        required
      />
      <input placeholder="Наименование" aria-label="Наименование" value={form.name} onChange={update("name")} required />
      <label>
        Валидно от
        <DateInput value={form.validFrom} onChange={(iso) => setForm((f) => ({ ...f, validFrom: iso }))} />
      </label>
      <button type="submit" disabled={busy}>
        Добави стойност
      </button>
    </form>
  );
}

export default function NomenclaturesPage() {
  // Избраният тип живее в URL — позволява deep-link към конкретна номенклатура.
  const [searchParams, setSearchParams] = useSearchParams();
  const [types, setTypes] = useState([]);
  const [selectedType, setSelectedTypeState] = useState(searchParams.get("type") || null);
  const [values, setValues] = useState([]);
  const [error, setError] = useState(null);
  const [loading, setLoading] = useState(true);
  const [busy, setBusy] = useState(false);

  function setSelectedType(type) {
    setSelectedTypeState(type);
    setSearchParams(type ? { type } : {}, { replace: true });
  }

  useEffect(() => {
    adminNomenclatures
      .types()
      .then((t) => {
        setTypes(t);
        // Пази вече избрания от URL тип, ако е валиден; иначе първи от списъка.
        setSelectedTypeState((current) => (current && t.includes(current) ? current : t[0] || null));
      })
      .catch((err) => setError(err.message))
      .finally(() => setLoading(false));
  }, []);

  function refreshValues(type) {
    if (!type) return;
    setLoading(true);
    adminNomenclatures
      .listAll(type)
      .then(setValues)
      .catch((err) => setError(err.message))
      .finally(() => setLoading(false));
  }

  useEffect(() => refreshValues(selectedType), [selectedType]);

  async function withBusy(action) {
    setBusy(true);
    setError(null);
    try {
      await action();
      refreshValues(selectedType);
      return true;
    } catch (err) {
      setError(err.message);
      return false;
    } finally {
      setBusy(false);
    }
  }

  return (
    <section>
      <h1>Номенклатури</h1>
      <p className="lead">
        Управление на контролираните речници (чл. 5, ал. 4 от Наредбата; чл. 11, ал. 6 НОИИСРЕАУ). Стари стойности
        остават валидни за исторически записи и след деактивиране — версиониране по период на валидност.
      </p>
      {error && (
        <FormError>
          {error}
        </FormError>
      )}
      <div className="toolbar">
        <select
          aria-label="Тип номенклатура"
          value={selectedType || ""}
          onChange={(e) => setSelectedType(e.target.value)}
        >
          {types.map((t) => (
            <option key={t} value={t}>
              {t}
            </option>
          ))}
        </select>
      </div>
      {loading ? (
        <p>Зареждане…</p>
      ) : (
        <>
          <ValuesTable
            items={values}
            busy={busy}
            onDeactivate={(id) =>
              withBusy(() => adminNomenclatures.deactivate(selectedType, id, todayIso()))
            }
            onReorder={(id, sortOrder) => withBusy(() => adminNomenclatures.reorder(selectedType, id, sortOrder))}
          />
          <h2>Добавяне на нова стойност</h2>
          <AddValueForm busy={busy} onSubmit={(payload) => withBusy(() => adminNomenclatures.add(selectedType, payload))} />
        </>
      )}
    </section>
  );
}

