import { useEffect, useMemo, useState } from "react";
import FormError from "../components/FormError";
import { institutionUsers } from "../api/institutionUsers";
import { maskEgn } from "../utils/egnMask";
import { validatePersonalIdentifier } from "../utils/egnValidate";
import MaskedIdentifier from "../components/MaskedIdentifier";
import StatusBadge from "../components/StatusBadge";
import Icon from "../components/Icon";
import { usePageHeader } from "../components/PageHeaderContext";
import { formatDate, sortByDateDesc } from "../utils/dateFormat";

const EMPTY_FORM = { fullName: "", personIdentifier: "" };

/** Само свободно търсене — без филтър "Всички/За одобрение" (той е уместен само на СП ниво). */
function matchesQuery(u, query) {
  const q = query.trim().toLowerCase();
  if (!q) return true;
  return [u.personIdentifier, u.fullName].filter(Boolean).some((f) => f.toLowerCase().includes(q));
}

export default function InstitutionUsersPage() {
  usePageHeader(
    "Потребители на институцията",
    "Оправомощени лица за календара за срещи (чл. 9, ал. 4 от Наредбата)"
  );
  const [list, setList] = useState([]);
  const [query, setQuery] = useState("");
  const [form, setForm] = useState({ ...EMPTY_FORM });
  const [error, setError] = useState(null);
  const [loading, setLoading] = useState(true);
  const [busy, setBusy] = useState(false);
  const [editingId, setEditingId] = useState(null);
  const [editForm, setEditForm] = useState({ ...EMPTY_FORM });

  const filteredList = useMemo(
    () => sortByDateDesc(list.filter((u) => matchesQuery(u, query)), (u) => u.createdAt),
    [list, query]
  );

  function refresh() {
    setLoading(true);
    institutionUsers
      .list()
      .then(setList)
      .catch((err) => setError(err.message))
      .finally(() => setLoading(false));
  }

  useEffect(refresh, []);

  function update(field, value) {
    setForm((prev) => ({ ...prev, [field]: value }));
  }

  async function handleCreate(e) {
    e.preventDefault();
    if (!validatePersonalIdentifier(form.personIdentifier).valid) {
      setError("Невалидно ЕГН/ЛНЧ.");
      return;
    }
    setBusy(true);
    setError(null);
    try {
      await institutionUsers.create(form);
      setForm({ ...EMPTY_FORM });
      refresh();
    } catch (err) {
      setError(err.message);
    } finally {
      setBusy(false);
    }
  }

  function startEdit(user) {
    setEditingId(user.id);
    setEditForm({ fullName: user.fullName, personIdentifier: user.personIdentifier || "" });
  }

  function cancelEdit() {
    setEditingId(null);
    setEditForm({ ...EMPTY_FORM });
  }

  async function saveEdit(id) {
    setBusy(true);
    setError(null);
    try {
      await institutionUsers.update(id, { fullName: editForm.fullName });
      cancelEdit();
      refresh();
    } catch (err) {
      setError(err.message);
    } finally {
      setBusy(false);
    }
  }

  async function toggleActive(user) {
    setBusy(true);
    setError(null);
    try {
      await (user.active ? institutionUsers.deactivate(user.id) : institutionUsers.activate(user.id));
      refresh();
    } catch (err) {
      setError(err.message);
    } finally {
      setBusy(false);
    }
  }

  return (
    <section>
      <p className="lead">
        Създавайте и управлявайте потребители за служители на Вашия орган по чл. 5, които ще протоколират срещи в
        календара. Виждате и управлявате само потребители на собствената си институция. Входът на служителите е през
        ЕГН/ЛНЧ (електронен подпис), без парола.
      </p>

      {error && (
        <FormError>
          {error}
        </FormError>
      )}

      <h2>Нов потребител</h2>
      <form className="stacked-form" onSubmit={handleCreate}>
        <label>
          ЕГН/ЛНЧ
          <input
            value={form.personIdentifier}
            onChange={(e) => update("personIdentifier", maskEgn(e.target.value))}
            inputMode="numeric"
            spellCheck={false}
            pattern="\d{10}"
            maxLength={10}
            required
          />
        </label>
        <label>
          Имена
          <input value={form.fullName} onChange={(e) => update("fullName", e.target.value)} required />
        </label>
        <button type="submit" disabled={busy}>
          Създай
        </button>
      </form>

      <h2>Съществуващи</h2>
      {loading ? (
        <p>Зареждане…</p>
      ) : (
        <>
          <div className="search-form">
            <div className="search-wrap">
              <span className="ic" aria-hidden="true">
                🔎
              </span>
              <input
                value={query}
                onChange={(e) => setQuery(e.target.value)}
                placeholder="Търсене по име или ЕГН/ЛНЧ..."
                aria-label="Търсене на потребители"
              />
            </div>
          </div>
          <div className="card">
          <table className="results-table">
          <thead>
            <tr>
              <th>ЕГН/ЛНЧ</th>
              <th>Имена</th>
              <th>Активен</th>
              <th>Създаден на</th>
              <th>Действия</th>
            </tr>
          </thead>
          <tbody>
            {filteredList.length === 0 && (
              <tr>
                <td colSpan={5}>Няма създадени потребители.</td>
              </tr>
            )}
            {filteredList.map((u) =>
              editingId === u.id ? (
                <tr key={u.id}>
                  <td>
                    <input
                      value={editForm.personIdentifier}
                      disabled
                      title="ЕГН/ЛНЧ не може да се редактира"
                      aria-label="ЕГН/ЛНЧ"
                      spellCheck={false}
                    />
                  </td>
                  <td>
                    <input
                      value={editForm.fullName}
                      onChange={(e) => setEditForm((prev) => ({ ...prev, fullName: e.target.value }))}
                      aria-label="Имена"
                      required
                    />
                  </td>
                  <td>
                    <StatusBadge label={u.active ? "Да" : "Не"} tone={u.active ? "success" : "error"} />
                  </td>
                  <td className="mono">{u.createdAt ? formatDate(u.createdAt) : "—"}</td>
                  <td className="row-actions">
                    <button type="button" disabled={busy} onClick={() => saveEdit(u.id)}>
                      Запази
                    </button>
                    <button type="button" className="link-button" disabled={busy} onClick={cancelEdit}>
                      Отказ
                    </button>
                  </td>
                </tr>
              ) : (
                <tr key={u.id}>
                  <td>
                    <MaskedIdentifier value={u.personIdentifier} />
                  </td>
                  <td>{u.fullName}</td>
                  <td>
                    <StatusBadge label={u.active ? "Да" : "Не"} tone={u.active ? "success" : "error"} />
                  </td>
                  <td className="mono">{u.createdAt ? formatDate(u.createdAt) : "—"}</td>
                  <td className="row-actions">
                    <button
                      type="button"
                      className="icon-button-link"
                      disabled={busy}
                      onClick={() => startEdit(u)}
                      title="Редактирай"
                      aria-label="Редактирай"
                    >
                      <Icon name="edit" />
                    </button>
                    <button
                      type="button"
                      className="icon-button-link"
                      disabled={busy}
                      onClick={() => toggleActive(u)}
                      title={u.active ? "Деактивирай" : "Активирай"}
                      aria-label={u.active ? "Деактивирай" : "Активирай"}
                    >
                      <Icon name={u.active ? "ban" : "check"} />
                    </button>
                  </td>
                </tr>
              )
            )}
          </tbody>
          </table>
          </div>
        </>
      )}
    </section>
  );
}
